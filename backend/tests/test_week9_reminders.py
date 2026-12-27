from datetime import timedelta
from io import StringIO
from unittest.mock import patch
from uuid import uuid4

from django.core.management import call_command, CommandError
from django.test import TestCase
from django.urls import reverse
from django.utils import timezone
from firebase_admin import messaging
from rest_framework.test import APIClient

from accounts.models import CentreAssignment, DeviceToken, User
from centres.models import Centre
from children.models import Child, FollowUpTask, Referral
from children.reminders import dispatch, eligible_devices


class ReminderTests(TestCase):
    def setUp(self):
        self.now = timezone.now()
        self.today = timezone.localdate(self.now)
        self.user = User.objects.create_user(username="aww9", role="aww")
        self.other = User.objects.create_user(username="other9", role="aww")
        self.centre = Centre.objects.create(name="Synthetic centre")
        self.assignment = CentreAssignment.objects.create(user=self.user, centre=self.centre)
        self.child = Child.objects.create(
            centre=self.centre, name="Synthetic child", sex="F", date_of_birth=self.today - timedelta(days=400),
            consent_status="recorded", consent_recorded_at=self.now)
        self.task = FollowUpTask.objects.create(child=self.child, due_on=self.today, reason="Private reason")
        self.client = APIClient()
        self.client.force_authenticate(self.user)
        self.url = reverse("push-device", args=[uuid4()])
        self.token = "synthetic:token-123"

    def register(self):
        reply = self.client.put(self.url, {"token": self.token}, format="json")
        self.assertEqual(reply.status_code, 204)
        self.assertEqual(reply.content, b"")

    def test_deleted_task_does_not_trigger_reminders(self):
        self.register()
        self.assertTrue(eligible_devices(self.now, self.today).exists())
        self.task.deleted_at = self.now
        self.task.save()
        self.assertFalse(eligible_devices(self.now, self.today).exists())

    def test_auth_and_validation(self):
        self.client.force_authenticate(None)
        self.assertEqual(self.client.put(self.url, {}, format="json").status_code, 401)
        self.client.force_authenticate(self.user)
        for data in [{"token": "bad token"}, {"token": "x" * 4097}, {"token": 123},
                     {"token": "test", "user": self.other.pk}]:
            self.assertEqual(self.client.put(self.url, data, format="json").status_code, 400)
        self.user.role = "caregiver"
        self.assertEqual(self.client.put(self.url, {"token": self.token}, format="json").status_code, 403)
        self.assertFalse(DeviceToken.objects.exists())

    def test_rotation_switch_and_scoped_delete(self):
        self.register()
        self.register()
        self.token = "rotated"
        self.register()
        self.assertEqual(DeviceToken.objects.get().token, "rotated")
        self.client.force_authenticate(self.other)
        self.assertEqual(self.client.put(self.url, {"token": "wrong"}, format="json").status_code, 409)
        self.assertEqual(self.client.delete(self.url).status_code, 204)
        self.assertEqual(DeviceToken.objects.get().user, self.user)
        self.register()
        self.assertEqual(DeviceToken.objects.get().user, self.other)
        self.assertEqual(self.client.delete(self.url).status_code, 204)
        self.assertFalse(DeviceToken.objects.exists())

    @patch("children.reminders.firebase_app", return_value="test-app")
    @patch("children.reminders.messaging.send")
    def test_private_message_and_daily_deduplication(self, send, app):
        self.register()
        FollowUpTask.objects.create(child=self.child, due_on=self.today - timedelta(days=1), reason="Previous")
        output = StringIO()
        call_command("send_follow_up_reminders", stdout=output)
        self.assertIn("dry-run eligible=1", output.getvalue())
        send.assert_not_called()
        call_command("send_follow_up_reminders", apply=True, user_id=self.other.pk, stdout=output)
        send.assert_not_called()
        for _ in range(2):
            call_command("send_follow_up_reminders", apply=True, stdout=output)
        send.assert_called_once()
        message = send.call_args.args[0]
        self.assertEqual(message.token, self.token)
        self.assertEqual(message.notification.body, "Open BalMitr to review your tasks.")
        self.assertFalse(message.data)
        self.assertNotIn(self.token, output.getvalue())
        self.assertEqual(send.call_args.kwargs["app"], "test-app")
        self.assertEqual(dispatch(self.now + timedelta(days=1), self.today + timedelta(days=1),
                                  apply=True)["accepted"], 1)

    def test_eligibility(self):
        self.register()

        def eligible():
            return dispatch(self.now, self.today)["eligible"]

        self.assertEqual(eligible(), 1)
        self.task.due_on = self.today + timedelta(days=1)
        self.task.save()
        self.assertEqual(eligible(), 0)
        self.task.due_on = self.today - timedelta(days=1)
        self.task.completed_on = self.today
        self.task.save()
        self.assertEqual(eligible(), 0)
        self.task.completed_on = None
        self.task.save()
        self.assertEqual(eligible(), 1)
        for obj, field, value in [
            (self.child, "consent_status", "withdrawn"), (self.child, "deleted_at", self.now),
            (self.centre, "deleted_at", self.now), (self.user, "is_active", False),
            (self.user, "role", "supervisor"),
        ]:
            old = getattr(obj, field)
            setattr(obj, field, value)
            obj.save()
            self.assertEqual(eligible(), 0)
            setattr(obj, field, old)
            obj.save()
        self.assertEqual(eligible(), 1)
        self.assignment.delete()
        self.assertEqual(eligible(), 0)

    @patch("children.reminders.send_reminder")
    def test_stale_device_and_refresh(self, send):
        self.register()
        DeviceToken.objects.update(refreshed_at=self.now - timedelta(days=31))
        dispatch(self.now, self.today, apply=True)
        send.assert_not_called()
        self.register()
        dispatch(self.now, self.today, apply=True)
        send.assert_called_once_with(self.token)

    @patch("children.reminders.send_reminder")
    def test_failure_retry_and_unregistered_cleanup(self, send):
        self.register()
        send.side_effect = OSError("private provider error")
        output = StringIO()
        with self.assertRaises(CommandError):
            call_command("send_follow_up_reminders", apply=True, stdout=output)
        self.assertNotIn("private provider error", output.getvalue())
        self.assertIsNone(DeviceToken.objects.get().last_reminder_on)
        send.side_effect = messaging.UnregisteredError("invalid")
        self.assertEqual(dispatch(self.now, self.today, apply=True)["expired"], 1)
        self.assertFalse(DeviceToken.objects.exists())

    def test_referral_transition_requires_assigned_worker(self):
        referral = Referral.objects.create(child=self.child, reason="Test", destination="Fixture")
        url = reverse("referral-detail", args=[referral.pk])
        body = {"status": "referred", "version": 1}
        self.client.force_authenticate(self.other)
        self.assertEqual(self.client.patch(url, body, format="json").status_code, 404)
        self.client.force_authenticate(self.user)
        for role in ("admin", "supervisor", "caregiver"):
            self.user.role = role
            self.assertEqual(self.client.patch(url, body, format="json").status_code, 403)
        self.user.role = "aww"
        self.assertEqual(self.client.patch(url, body, format="json").status_code, 200)
