"""Isolated synthetic API checks. No Firebase, live children or live database."""
from datetime import timedelta
from time import perf_counter
from unittest.mock import patch
from uuid import uuid4

from django.core.cache import cache
from django.test import TestCase, override_settings
from django.urls import reverse
from django.utils import timezone
from rest_framework.test import APIClient

from accounts.models import CentreAssignment, User
from centres.models import Centre
from children.measurement_services import AssessmentUnavailable
from children.models import Child, FollowUpTask, Measurement, SyncReceipt


@override_settings(GROWTH_ASSESSMENT_ENABLED=False)
class SyncTests(TestCase):
    def setUp(self):
        cache.clear()
        self.addCleanup(cache.clear)
        self.user = User.objects.create_user(username="synthetic-sync", role="aww")
        self.centre = Centre.objects.create(name="Synthetic sync")
        self.assignment = CentreAssignment.objects.create(user=self.user, centre=self.centre)
        self.today = timezone.localdate()
        self.child = Child.objects.create(
            name="Synthetic", centre=self.centre, sex="F", date_of_birth=self.today - timedelta(days=500),
            consent_status="recorded", consent_recorded_at=timezone.now(),
        )
        self.client = APIClient()
        self.client.force_authenticate(self.user)
        self.scope = {"centre_id": str(self.centre.pk)}

    def task(self):
        return dict(operation_id=str(uuid4()), entity_type="follow_up_task", operation_type="CREATE",
                    entity_client_uuid=str(uuid4()), payload_version=1, child_id=str(self.child.pk),
                    payload={"reason": "Synthetic task", "due_on": str(self.today)})

    def post(self, *items):
        return self.client.post(reverse("sync-push"), {**self.scope, "operations": items}, format="json")

    def push(self, *items):
        response = self.post(*items)
        self.assertEqual(response.status_code, 200, response.data)
        return response.data["results"]

    def pull(self, kind="follow_up_task", **options):
        return self.client.get(reverse("sync-pull"), {**self.scope, "entity_type": kind, **options})

    def test_mixed_batch_replay_and_collision(self):
        item = self.task()
        results = self.push(item, {**self.task(), "payload": {}}, None, self.task())
        self.assertEqual([x["status"] for x in results], ["accepted", "invalid", "invalid", "accepted"])
        self.assertEqual(self.push(item)[0], results[0])
        self.assertEqual(self.push({**item, "payload": {}})[0]["status"], "conflict")
        self.assertEqual(FollowUpTask.objects.count(), 2)
        self.assertNotIn("Synthetic task", str(list(SyncReceipt.objects.values())))

    def test_stale_edit_and_replay_after_update(self):
        item = self.task()
        created = self.push(item)
        edit = dict(item, operation_id=str(uuid4()), operation_type="UPDATE", base_server_version=1,
                    payload={"reason": "Edited"})
        result = self.push(edit)
        self.assertEqual(result[0]["version"], 2)
        self.assertEqual(self.push(edit), result)
        self.assertEqual(self.push(item), created)
        self.assertEqual(self.push(dict(edit, operation_id=str(uuid4())))[0]["status"], "conflict")
        self.assertEqual(FollowUpTask.objects.get().version, 2)

    def test_measurement_retry_rolls_back_only_one_item(self):
        visit = dict(self.task(), entity_type="measurement", payload={
            "measurement_date": str(self.today), "weight_kg": "10", "length_height_cm": "75",
            "position": "lying", "oedema": False,
        })
        with patch("children.measurement_services.pending_growth_assessment", side_effect=AssessmentUnavailable):
            results = self.push(visit, self.task())
        self.assertEqual([r["status"] for r in results], ["retry", "accepted"])
        self.assertFalse(Measurement.objects.exists())
        self.assertEqual(self.push(visit)[0]["status"], "accepted")
        self.assertEqual(self.push(dict(visit, operation_id=str(uuid4())))[0]["status"], "accepted")
        self.assertEqual(Measurement.objects.count(), 1)
        self.assertEqual(len(self.pull("measurement").data["changes"]), 1)
        edit = dict(visit, operation_id=str(uuid4()), operation_type="UPDATE", base_server_version=1)
        self.assertEqual(self.push(edit)[0]["status"], "conflict")

    def test_cursor_scope_tombstone_and_revocation(self):
        self.push(self.task(), self.task(), self.task())
        first = self.pull(limit=1)
        self.assertEqual(first["Cache-Control"], "private, no-store")
        token = first.data["next_cursor"]
        self.assertIsNone(first.data["watermark"])
        self.assertEqual(self.pull("child", cursor=token).status_code, 400)
        self.assertEqual(self.pull(cursor=token + "x").status_code, 400)
        last = self.pull(cursor=token).data
        self.assertIsNone(last["next_cursor"])
        ids = {r["server_id"] for r in first.data["changes"] + last["changes"]}
        self.assertEqual(len(ids), 3)
        task = FollowUpTask.objects.first()
        task.deleted_at = timezone.now()
        task.version += 1
        task.save()
        changes = self.pull(updated_since=last["watermark"].isoformat()).data["changes"]
        deleted = next(row for row in changes if row["server_id"] == str(task.pk))
        self.assertTrue(deleted["purge"])
        self.assertIsNone(deleted["payload"])
        self.assignment.delete()
        self.assertEqual(self.pull(cursor=token).status_code, 403)
        self.assertEqual(self.post(self.task()).status_code, 403)

    def test_consent_withdrawal_and_foreign_children(self):
        self.child.consent_status = "withdrawn"
        self.child.save()
        self.assertEqual(self.push(self.task())[0]["status"], "denied")
        change = self.pull("child").data["changes"][0]
        self.assertTrue(change["purge"])
        self.assertIsNone(change["payload"])
        self.child.centre = Centre.objects.create(name="Other synthetic")
        self.child.consent_status = "recorded"
        self.child.save()
        self.assertEqual(self.push(self.task())[0]["status"], "denied")
        self.assertEqual(self.pull("child").data["changes"], [])

    def test_registration_and_admin_only_delete(self):
        create = self.task()
        del create["child_id"]
        create.update(entity_type="child", payload={
            "name": "Another synthetic child", "date_of_birth": str(self.today), "sex": "M",
            "guardian": {"name": "Synthetic guardian"}, "consent": {"status": "recorded", "notice_version": "v1"},
        })
        self.assertEqual(self.push(create)[0]["status"], "accepted")
        delete = dict(create, operation_id=str(uuid4()), operation_type="DELETE", base_server_version=1, payload={})
        self.assertEqual(self.push(delete)[0]["status"], "denied")
        self.user.role = "admin"
        self.user.save()
        delete["operation_id"] = str(uuid4())
        self.assertEqual(self.push(delete)[0]["version"], 2)
        self.assertEqual(sum(c["purge"] for c in self.pull("child").data["changes"]), 1)

    def test_batch_and_role_limits(self):
        self.assertEqual(self.push(dict(self.task(), operation_id=True))[0]["status"], "invalid")
        self.assertEqual(self.post(*[self.task() for _ in range(51)]).status_code, 400)
        self.assertEqual(self.pull(limit=201).status_code, 400)
        self.user.role = "supervisor"
        self.user.save()
        self.assertEqual(self.post(self.task()).status_code, 403)
        self.assertEqual(self.pull().status_code, 200)
        self.client.force_authenticate(None)
        self.assertEqual(self.pull().status_code, 401)

    def test_throttled_push(self):
        with patch("rest_framework.throttling.ScopedRateThrottle.THROTTLE_RATES", {"sync_push": "1/minute"}):
            self.assertEqual(self.post(self.task()).status_code, 200)
            self.assertEqual(self.post(self.task()).status_code, 429)
        self.assertEqual(FollowUpTask.objects.count(), 1)

    def test_synthetic_batch_load(self):
        items = [self.task() for _ in range(50)]
        start = perf_counter()
        first = self.push(*items)
        written = perf_counter()
        self.assertTrue(all(row["status"] == "accepted" for row in first))
        self.assertEqual(self.push(*items), first)
        replayed = perf_counter()
        self.assertEqual(len(self.pull().data["changes"]), 50)
        print(f"Synthetic 50 items: push={written - start:.3f}s replay={replayed - written:.3f}s "
              f"pull={perf_counter() - replayed:.3f}s")
