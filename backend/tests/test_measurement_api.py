import uuid
from datetime import timedelta
from unittest.mock import patch

from django.contrib.auth import get_user_model
from django.test import TestCase
from django.urls import reverse
from django.utils import timezone
from rest_framework.test import APIClient

from accounts.models import AuditEvent, CentreAssignment
from centres.models import Centre
from children.models import Child, Measurement


class MeasurementApiTests(TestCase):
    def setUp(self):
        users = get_user_model()
        self.worker = users.objects.create_user(username="measurement-worker", role="aww")
        self.supervisor = users.objects.create_user(username="measurement-supervisor", role="supervisor")
        self.admin = users.objects.create_user(username="measurement-admin", role="admin")
        self.centre = Centre.objects.create(name="Synthetic centre")
        for user in (self.worker, self.supervisor, self.admin):
            CentreAssignment.objects.create(user=user, centre=self.centre)
        self.child = Child.objects.create(centre=self.centre, name="Synthetic", sex="F", consent_status="recorded", date_of_birth=timezone.localdate() - timedelta(days=365))
        self.client = APIClient()
        self.client.force_authenticate(self.worker)
        self.url = reverse("measurement-list", args=[self.child.pk])
        self.payload = {"client_uuid": str(uuid.uuid4()), "measurement_date": str(timezone.localdate()), "weight_kg": "9.10", "length_height_cm": "75.00", "position": "lying", "oedema": False, "muac_mm": None}

    def create(self):
        return self.client.post(self.url, self.payload, format="json")

    def test_create_retry_history_and_audit(self):
        created = self.create()
        self.assertEqual(created.status_code, 201)
        self.assertIsNone(created.data["assessment"])
        self.assertIsNone(created.data["method_warning"])
        self.assertEqual(self.create().status_code, 200)
        self.assertEqual(Measurement.objects.count(), 1)
        self.assertEqual(AuditEvent.objects.filter(entity_type="measurement", action="create").count(), 1)
        history = self.client.get(reverse("growth-history", args=[self.child.pk]))
        self.assertEqual(history.status_code, 200)
        self.assertEqual(history.data["count"], 1)
        self.assertIsNone(history.data["results"][0]["assessment"])

    def test_validation_and_position_warning(self):
        for field, value in (("weight_kg", "0"), ("length_height_cm", "NaN"), ("oedema", "false"), ("position", "unknown"), ("measurement_date", str(self.child.date_of_birth - timedelta(days=1))), ("measurement_date", str(timezone.localdate() + timedelta(days=1)))):
            invalid = dict(self.payload, **{field: value})
            self.assertEqual(self.client.post(self.url, invalid, format="json").status_code, 400, field)
        self.payload["position"] = "standing"
        result = self.create()
        self.assertEqual(result.status_code, 201)
        self.assertEqual(result.data["method_warning"], "position_differs_from_age_guidance")

    def test_edit_version_conflict_and_soft_delete(self):
        result = self.create()
        detail = reverse("measurement-detail", args=[self.child.pk, result.data["id"]])
        update = dict(self.payload, version=1, weight_kg="9.20")
        self.assertEqual(self.client.put(detail, update, format="json").status_code, 200)
        self.assertEqual(self.client.put(detail, update, format="json").status_code, 409)
        self.assertEqual(AuditEvent.objects.filter(entity_type="measurement", action="update").count(), 1)
        self.assertEqual(self.client.delete(detail).status_code, 403)
        self.client.force_authenticate(self.admin)
        self.assertEqual(self.client.delete(detail).status_code, 204)
        self.assertEqual(self.client.get(detail).status_code, 404)
        self.assertEqual(AuditEvent.objects.filter(entity_type="measurement", action="delete").count(), 1)
        self.assertIsNotNone(Measurement.objects.get(pk=result.data["id"]).deleted_at)

    def test_scope_roles_and_consent(self):
        other_centre = Centre.objects.create(name="Other")
        other = Child.objects.create(centre=other_centre, name="Other", sex="M", date_of_birth=timezone.localdate(), consent_status="recorded")
        self.assertEqual(self.client.get(reverse("measurement-list", args=[other.pk])).status_code, 404)
        self.child.consent_status = "withdrawn"
        self.child.save()
        self.assertEqual(self.create().status_code, 400)
        self.client.force_authenticate(self.supervisor)
        self.assertEqual(self.client.get(self.url).status_code, 200)
        self.assertEqual(self.create().status_code, 403)
        self.client.force_authenticate(None)
        self.assertEqual(self.client.get(self.url).status_code, 401)

    def test_audit_failure_rolls_back_write(self):
        with patch("children.measurement_services.AuditEvent.objects.create", side_effect=RuntimeError("audit unavailable")):
            with self.assertRaises(RuntimeError):
                self.create()
        self.assertFalse(Measurement.objects.exists())
