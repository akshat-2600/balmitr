from unittest.mock import patch
from uuid import UUID, uuid4

from django.contrib.auth import get_user_model
from django.test import TestCase
from django.urls import reverse
from django.utils import timezone
from rest_framework.test import APIClient

from accounts.models import AuditEvent, CentreAssignment
from centres.models import Centre
from children.models import Child


class ChildAuditTests(TestCase):
    def setUp(self):
        users = get_user_model()
        self.worker = users.objects.create_user(username="week5-worker", role="aww")
        self.admin = users.objects.create_user(username="week5-admin", role="admin")
        self.centre = Centre.objects.create(name="Synthetic")
        CentreAssignment.objects.create(user=self.worker, centre=self.centre)
        CentreAssignment.objects.create(user=self.admin, centre=self.centre)
        self.client = APIClient()
        self.client.force_authenticate(self.worker)
        self.payload = {
            "client_uuid": str(uuid4()), "centre_id": str(self.centre.pk),
            "name": "Synthetic child", "date_of_birth": str(timezone.localdate()),
            "sex": "F", "guardian": {"name": "Synthetic guardian"},
            "consent": {"status": "pending"},
        }

    def test_create_update_retry_and_request_correlation(self):
        created = self.client.post(reverse("child-list"), self.payload, format="json")
        self.assertEqual(created.status_code, 201)
        request_id = UUID(created["X-Request-ID"])
        event = AuditEvent.objects.get(entity_id=created.data["id"], action="create")
        self.assertEqual(event.request_id, request_id)
        self.assertEqual(event.actor, self.worker)
        self.assertEqual(self.client.post(reverse("child-list"), self.payload, format="json").status_code, 200)
        self.assertEqual(AuditEvent.objects.count(), 1)
        data = {key: value for key, value in self.payload.items() if key != "centre_id"}
        data["name"] = "Changed synthetic child"
        updated = self.client.put(reverse("child-detail", args=[created.data["id"]]), data, format="json")
        self.assertEqual(updated.status_code, 200)
        self.assertEqual(AuditEvent.objects.filter(entity_id=created.data["id"], action="update").count(), 1)

    def test_scoped_admin_delete_creates_tombstone_and_audit(self):
        created = self.client.post(reverse("child-list"), self.payload, format="json")
        url = reverse("child-detail", args=[created.data["id"]])
        self.assertEqual(self.client.delete(url).status_code, 403)
        self.client.force_authenticate(self.admin)
        deleted = self.client.delete(url)
        self.assertEqual(deleted.status_code, 204)
        self.assertEqual(self.client.get(url).status_code, 404)
        child = Child.objects.get(pk=created.data["id"])
        self.assertIsNotNone(child.deleted_at)
        self.assertEqual(AuditEvent.objects.get(entity_id=child.pk, action="delete").request_id, UUID(deleted["X-Request-ID"]))
        feed = self.client.get(reverse("child-deleted"), {"centre_id": str(self.centre.pk)})
        self.assertEqual(feed.data["results"][0]["client_uuid"], self.payload["client_uuid"])

    def test_audit_failure_rolls_back_child_registration(self):
        with patch("children.services.AuditEvent.objects.create", side_effect=RuntimeError("audit unavailable")):
            with self.assertRaises(RuntimeError):
                self.client.post(reverse("child-list"), self.payload, format="json")
        self.assertFalse(Child.objects.exists())

    def test_cross_centre_delete_denied(self):
        other = Centre.objects.create(name="Other synthetic")
        child = Child.objects.create(centre=other, name="Synthetic", date_of_birth=timezone.localdate(), sex="M")
        self.client.force_authenticate(self.admin)
        self.assertEqual(self.client.delete(reverse("child-detail", args=[child.pk])).status_code, 404)
        child.refresh_from_db()
        self.assertIsNone(child.deleted_at)
        self.assertFalse(AuditEvent.objects.exists())
