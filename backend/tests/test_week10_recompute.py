from datetime import timedelta
from importlib.util import find_spec
from unittest import skipUnless
from unittest.mock import patch
from uuid import uuid4

from django.core.cache import cache
from django.test import TestCase, override_settings
from django.urls import reverse
from django.utils import timezone
from rest_framework.test import APIClient

from accounts.models import CentreAssignment, User
from centres.models import Centre
from children.models import Child, GrowthAssessment, Measurement, RiskAssessment, SyncReceipt
from children.risk_service import RiskUnavailable


@skipUnless(find_spec("balmitr_ml"), "Requires the growth Docker image")
@override_settings(GROWTH_ASSESSMENT_ENABLED=True, RISK_PREVIEW_ENABLED=True, RECOMMENDATION_RULES_PATH="")
class SyncRecomputeTests(TestCase):
    def setUp(self):
        cache.clear()
        self.addCleanup(cache.clear)
        self.user = User.objects.create_user(username="synthetic-recompute", role="aww")
        self.centre = Centre.objects.create(name="Synthetic recompute")
        CentreAssignment.objects.create(user=self.user, centre=self.centre)
        self.client = APIClient()
        self.client.force_authenticate(self.user)
        self.day = timezone.localdate()
        self.registration = dict(
            name="Synthetic child", guardian={"name": "Synthetic guardian"}, sex="F",
            date_of_birth=str(self.day - timedelta(days=500)),
            consent={"status": "recorded", "notice_version": "synthetic"},
        )
        self.child_key = str(uuid4())
        self.child_id = self.send(dict(
            operation_id=str(uuid4()), entity_type="child", operation_type="CREATE",
            entity_client_uuid=self.child_key, payload=self.registration, payload_version=1,
        ))["server_id"]
        self.visit = dict(
            operation_id=str(uuid4()), entity_type="measurement", operation_type="CREATE",
            entity_client_uuid=str(uuid4()), child_id=self.child_id, payload_version=1,
            payload=dict(measurement_date=str(self.day), weight_kg="10.00", length_height_cm="80.00",
                         position="lying", oedema=False),
        )

    def send(self, operation):
        response = self.client.post(reverse("sync-push"), {
            "centre_id": str(self.centre.pk), "operations": [operation],
        }, format="json")
        self.assertEqual(response.status_code, 200, response.data)
        return response.data["results"][0]

    def edit(self, **changes):
        return self.send(dict(
            operation_id=str(uuid4()), entity_type="child", operation_type="UPDATE",
            entity_client_uuid=self.child_key, payload_version=1, base_server_version=1,
            payload={**self.registration, **changes},
        ))

    def test_replay_and_backdated_measurement(self):
        first = self.send(self.visit)
        self.assertEqual(first["derived"]["risk"], "refreshed")
        self.assertEqual(first["derived"]["recommendations"], "unavailable")
        original = RiskAssessment.objects.get()
        self.assertEqual(self.send(self.visit), first)
        self.send(dict(self.visit, operation_id=str(uuid4())))
        self.assertEqual(RiskAssessment.objects.get().assessed_at, original.assessed_at)
        self.assertEqual(GrowthAssessment.objects.count(), 1)
        older = dict(self.visit, operation_id=str(uuid4()), entity_client_uuid=str(uuid4()),
                     payload=dict(self.visit["payload"], measurement_date=str(self.day - timedelta(days=30))))
        self.assertEqual(self.send(older)["status"], "accepted")
        self.assertEqual(GrowthAssessment.objects.count(), 2)
        self.assertNotEqual(RiskAssessment.objects.get().fingerprint, original.fingerprint)

    def test_demographic_correction_retains_history(self):
        self.send(self.visit)
        self.assertEqual(self.edit(sex="M")["status"], "accepted")
        self.assertEqual(Measurement.objects.get().version, 2)
        self.assertEqual(list(GrowthAssessment.objects.order_by("measurement_version").values_list(
            "child_sex", flat=True)), ["F", "M"])
        self.assertEqual(RiskAssessment.objects.count(), 1)

    def test_withdrawal_removes_materialized_risk(self):
        self.send(self.visit)
        self.assertEqual(self.edit(consent={"status": "withdrawn"})["derived"]["status"], "purge")
        self.assertFalse(RiskAssessment.objects.exists())
        self.assertEqual(Child.objects.get().consent_status, "withdrawn")

    def test_failed_risk_rolls_back_and_allows_retry(self):
        with patch("children.sync_recompute.risk_for", side_effect=RiskUnavailable):
            self.assertEqual(self.send(self.visit)["status"], "retry")
        self.assertFalse(Measurement.objects.exists())
        self.assertFalse(GrowthAssessment.objects.exists())
        self.assertFalse(SyncReceipt.objects.filter(operation_id=self.visit["operation_id"]).exists())
        self.assertEqual(self.send(self.visit)["status"], "accepted")
