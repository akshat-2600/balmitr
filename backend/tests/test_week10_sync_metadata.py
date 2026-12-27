"""Synthetic sync fixtures only. No production data, credentials or external services."""
from datetime import timedelta
from time import perf_counter
from uuid import UUID

from django.test import TestCase
from django.urls import reverse
from django.utils import timezone
from rest_framework.exceptions import ValidationError
from rest_framework.test import APIClient

from accounts.models import CentreAssignment, User
from centres.models import Centre
from children.models import Child, FollowUpTask, HomeVisit, Intervention, Measurement, Referral
from children.sync_metadata import Conflict, Cursor, delta_page, delta_query, require_version


class SyncMetadataTests(TestCase):
    def setUp(self):
        self.now = timezone.now()
        self.day = timezone.localdate()
        self.user = User.objects.create_user(username="synthetic-sync-worker", role="aww")
        self.centre = Centre.objects.create(name="Synthetic sync centre")
        self.assignment = CentreAssignment.objects.create(user=self.user, centre=self.centre)
        self.child = Child.objects.create(
            centre=self.centre, name="Synthetic sync child", sex="F",
            date_of_birth=self.day - timedelta(days=400),
            consent_status="recorded", consent_recorded_at=self.now,
        )
        self.scope = dict(user=self.user, centre_id=self.centre.pk,
                          updated_since=self.now, until=self.now + timedelta(minutes=1))

    def seed_tasks(self, count):
        FollowUpTask.objects.bulk_create([
            FollowUpTask(id=UUID(int=i), child=self.child, due_on=self.day, reason="Synthetic sync task")
            for i in range(1, count + 1)
        ], batch_size=100)
        FollowUpTask.objects.filter(child=self.child).update(updated_at=self.now)

    def test_equal_timestamp_paging_and_replay(self):
        self.seed_tasks(3)
        first, cursor = delta_page(FollowUpTask, limit=2, **self.scope)
        self.assertEqual(cursor, Cursor(self.now, UUID(int=2)))
        second, end = delta_page(FollowUpTask, after=cursor, limit=2, **self.scope)
        self.assertIsNone(end)
        self.assertEqual([c.client_uuid.int for c in first + second], [1, 2, 3])
        self.assertEqual(delta_page(FollowUpTask, **self.scope)[0], first + second)
        FollowUpTask.objects.filter(pk=UUID(int=1)).update(updated_at=self.scope["until"] + timedelta(seconds=1))
        self.assertEqual(len(delta_page(FollowUpTask, **self.scope)[0]), 2)

    def test_care_deletion_is_metadata_only(self):
        self.seed_tasks(1)
        task = FollowUpTask.objects.get(child=self.child)
        task.deleted_at = self.now
        task.version += 1
        task.save()
        changes, _ = delta_page(FollowUpTask, **self.scope)
        self.assertTrue(changes[0].purge)
        self.assertEqual(changes[0].version, 2)
        self.assertFalse(hasattr(changes[0], "reason"))
        client = APIClient()
        client.force_authenticate(self.user)
        url = reverse("follow-up-task-detail", args=[task.pk])
        self.assertEqual(client.get(url).status_code, 404)
        self.assertEqual(client.patch(url, {"version": 2, "reason": "Edit"}, format="json").status_code, 404)

    def test_withdrawal_and_revocation(self):
        self.seed_tasks(1)
        self.child.consent_status = "withdrawn"
        self.child.save()
        self.assertTrue(delta_page(Child, **self.scope)[0][0].purge)
        self.assertEqual(delta_page(FollowUpTask, **self.scope), ([], None))
        self.child.consent_status = "recorded"
        self.child.save()
        self.assertFalse(delta_page(Child, **self.scope)[0][0].purge)
        self.assignment.delete()
        for model in (Child, FollowUpTask):
            self.assertEqual(delta_page(model, **self.scope), ([], None))

    def test_measurement_identity_and_tombstone(self):
        visit = Measurement.objects.create(
            child=self.child, measurement_date=self.day, weight_kg=10, length_height_cm=75,
            position="lying", oedema=False, measured_by=self.user, deleted_at=self.now,
        )
        changes, _ = delta_page(Measurement, **self.scope)
        self.assertEqual(changes[0].client_uuid, visit.client_uuid)
        self.assertTrue(changes[0].purge)
        self.child.deleted_at = self.now
        self.child.save()
        self.assertTrue(delta_page(Child, **self.scope)[0][0].purge)
        self.assertEqual(delta_page(Measurement, **self.scope), ([], None))

    def test_reject_invalid_scope_and_version(self):
        for override in ({"limit": True}, {"limit": 201}, {"until": self.now - timedelta(seconds=1)},
                         {"after": Cursor(self.now, "invalid")}, {"updated_since": None}):
            with self.assertRaises(ValidationError):
                delta_page(Child, **{**self.scope, **override})
        with self.assertRaises(ValidationError):
            delta_page(User, **self.scope)
        for version in (None, True, 0, "1", 1.0):
            with self.assertRaises(ValidationError):
                require_version(self.child, version)
        require_version(self.child, 1)
        with self.assertRaises(Conflict):
            require_version(self.child, 2)
        self.child.deleted_at = self.now
        with self.assertRaises(Conflict):
            require_version(self.child, 1)

    def test_synthetic_delta_cost(self):
        self.seed_tasks(1000)
        for model in (Measurement, FollowUpTask, Referral, HomeVisit, Intervention):
            self.assertIn(["updated_at", "id"], [index.fields for index in model._meta.indexes])
        query = delta_query(FollowUpTask, **self.scope)[:101]
        plan = query.explain()
        self.assertTrue(plan)
        start = perf_counter()
        with self.assertNumQueries(1):
            rows, cursor = delta_page(FollowUpTask, **self.scope)
        elapsed = (perf_counter() - start) * 1000
        self.assertEqual(len(rows), 100)
        self.assertIsNotNone(cursor)
        print(f"Synthetic sync: 100/1000 rows, one query, {elapsed:.2f} ms. Plan:\n{plan}")
