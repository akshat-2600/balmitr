from datetime import date, timedelta
from importlib.util import find_spec
from unittest import skipUnless

from django.core.cache import cache
from django.core.management import call_command
from django.test import TestCase
from django.utils import timezone
from rest_framework.test import APIClient

from accounts.models import CentreAssignment, User
from centres.models import Centre
from children.models import CaregiverAccess, Child, Guardian, GuardianChild, FollowUpTask, Measurement
from foods.models import Guidance


class FamilyTests(TestCase):
    def setUp(self):
        cache.clear()
        self.addCleanup(cache.clear)
        self.client = APIClient()
        self.worker = User.objects.create_user("worker", role="aww")
        self.parent = User.objects.create_user("parent", role="caregiver")
        self.other = User.objects.create_user("other", role="caregiver")
        centre = Centre.objects.create(name="Synthetic")
        CentreAssignment.objects.create(centre=centre, user=self.worker)
        self.child = Child.objects.create(centre=centre, name="Example", sex="F",
            date_of_birth=timezone.localdate() - timedelta(days=300),
            consent_status="recorded", consent_recorded_at=timezone.now())
        GuardianChild.objects.create(child=self.child, guardian=Guardian.objects.create(name="Private"))
        self.url = f"/api/v1/children/{self.child.pk}/caregiver-link/"
        self.family = "/api/v1/caregiver/children/"
        self.redeem = "/api/v1/caregiver/redeem/"

    def issue(self):
        self.client.force_authenticate(self.worker)
        reply = self.client.post(self.url, {"recipient": self.parent.pk}, format="json")
        self.assertEqual(reply.status_code, 201)
        self.assertNotIn(reply.data["code"], CaregiverAccess.objects.get().digest)
        self.client.force_authenticate(self.parent)
        return reply.data

    def test_account_binding_and_revocation(self):
        code = self.issue()
        self.client.force_authenticate(self.other)
        self.assertEqual(self.client.post(self.redeem, code, format="json").status_code, 404)
        self.client.force_authenticate(self.parent)
        self.assertEqual(self.client.get(self.family).data, [])
        reply = self.client.post(self.redeem, code, format="json", HTTP_ACCEPT_LANGUAGE="hi-IN")
        self.assertEqual(reply.status_code, 200)
        self.assertEqual(reply["Content-Language"], "hi")
        self.assertEqual(self.client.post(self.redeem, code, format="json").status_code, 404)
        FollowUpTask.objects.create(child=self.child, due_on=date(2027, 1, 12), reason="Private")
        Measurement.objects.create(child=self.child, measurement_date=timezone.localdate(), weight_kg=8,
            length_height_cm=72, position="lying", oedema=False, measured_by=self.worker)
        result = self.client.get(self.family)
        self.assertEqual(len(result.data[0]["growth"]), 1)
        self.assertEqual(result.data[0]["next_visit"], date(2027, 1, 12))
        self.assertNotIn(b"Private", result.content)
        self.assertIn("no-store", result["Cache-Control"])
        self.assertEqual(self.client.post(self.family, {}, format="json").status_code, 405)
        self.assertIn(self.client.get(f"/api/v1/children/{self.child.pk}/").status_code, (403, 404))
        self.client.force_authenticate(self.other)
        self.assertEqual(self.client.get(self.family).data, [])
        self.client.force_authenticate(self.worker)
        self.assertEqual(self.client.delete(self.url).status_code, 204)
        self.client.force_authenticate(self.parent)
        self.assertEqual(self.client.get(self.family).data, [])

    def test_consent_loss_and_expiry(self):
        code = self.issue()
        CaregiverAccess.objects.update(expires_at=timezone.now())
        self.assertEqual(self.client.post(self.redeem, code, format="json").status_code, 404)
        code = self.issue()
        self.assertEqual(self.client.post(self.redeem, code, format="json").status_code, 200)
        Child.objects.update(consent_status="withdrawn")
        self.assertEqual(self.client.get(self.family).data, [])
        self.client.force_authenticate(self.worker)
        self.assertEqual(self.client.post(self.url, {"recipient": self.parent.pk}, format="json").status_code, 404)

    def test_rotation_and_guardian_changes(self):
        old = self.issue()
        new = self.issue()
        self.assertEqual(self.client.post(self.redeem, old, format="json").status_code, 404)
        self.assertEqual(self.client.post(self.redeem, new, format="json").status_code, 200)
        from children.services import update_child
        update_child(child=self.child, actor=self.worker, data=dict(
            client_uuid=self.child.client_uuid, name=self.child.name, date_of_birth=self.child.date_of_birth,
            sex=self.child.sex, guardian={"name": "Replacement"}, consent={"status": "recorded"}))
        self.assertEqual(self.client.get(self.family).data, [])

    def test_rate_limit_and_invalid_input(self):
        self.client.force_authenticate(self.parent)
        for _ in range(6):
            self.assertEqual(self.client.post(self.redeem, {"code": "bad"}, format="json").status_code, 400)
        self.assertEqual(self.client.post(self.redeem, {"code": "bad"}, format="json").status_code, 429)

    def test_staff_scope(self):
        for role in ("aww", "supervisor", "caregiver"):
            self.client.force_authenticate(User.objects.create_user(role, role=role))
            self.assertEqual(self.client.post(self.url, {"recipient": self.parent.pk}, format="json").status_code, 404)

    @skipUnless(find_spec("balmitr_ml"), "Requires growth image")
    def test_bilingual_drafts_are_private(self):
        call_command("seed_guidance")
        call_command("seed_guidance")
        self.assertEqual(Guidance.objects.count(), 8)
        code = self.issue()
        self.client.post(self.redeem, code, format="json")
        self.assertEqual(self.client.get(self.family).data[0]["guidance"], [])
        Guidance.objects.filter(topic="support", language="hi").update(
            reviewed=True, reviewer="Synthetic", translation_reviewer="Synthetic")
        self.assertEqual(len(self.client.get(self.family, HTTP_ACCEPT_LANGUAGE="hi").data[0]["guidance"]), 1)
        self.assertEqual(self.client.get(self.family).data[0]["guidance"], [])
