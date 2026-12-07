import uuid
from datetime import timedelta
from importlib.util import find_spec
from unittest import skipUnless
from unittest.mock import patch

from django.contrib.auth import get_user_model
from django.test import TestCase, override_settings
from django.urls import reverse
from django.utils import timezone
from rest_framework.test import APIClient

from accounts.models import CentreAssignment
from centres.models import Centre
from children.growth_service import GrowthUnavailable
from children.models import Child, GrowthAssessment, Measurement


@override_settings(GROWTH_ASSESSMENT_ENABLED=True)
class AssessmentApiTests(TestCase):
    def setUp(self):
        self.worker = get_user_model().objects.create_user(username="week6-worker", role="aww")
        self.centre = Centre.objects.create(name="Synthetic centre")
        CentreAssignment.objects.create(user=self.worker, centre=self.centre)
        self.child = Child.objects.create(centre=self.centre, name="Synthetic", sex="F", consent_status="recorded",
                                          date_of_birth=timezone.localdate() - timedelta(days=365))
        self.client = APIClient()
        self.client.force_authenticate(self.worker)
        self.url = reverse("measurement-list", args=[self.child.pk])
        self.data = {"client_uuid": str(uuid.uuid4()), "measurement_date": str(timezone.localdate()),
                     "weight_kg": "9.00", "length_height_cm": "75.00", "position": "lying",
                     "oedema": False, "muac_mm": None}
        # A fake engine response exercises integration; these are not clinical values.
        self.engine_result = {"ok": True, "engine_version": "test-engine", "reference_version": "test-reference",
                              "indicators": {}, "warnings": [], "overall": None}
        self.engine = patch("children.measurement_services.assess_measurement", return_value=self.engine_result)
        self.engine.start()
        self.addCleanup(self.engine.stop)

    def create(self, data=None):
        return self.client.post(self.url, data if data is not None else self.data, format="json")

    def test_assessment_created_once_and_versioned_on_edit(self):
        first = self.create()
        self.assertEqual(first.status_code, 201)
        self.assertEqual(first.data["assessment"]["engine_version"], "test-engine")
        self.assertEqual(first.data["assessment"]["review_status"], "clinical_review_pending")
        self.assertEqual(self.create().status_code, 200)
        self.assertEqual(GrowthAssessment.objects.count(), 1)
        detail = reverse("measurement-detail", args=[self.child.pk, first.data["id"]])
        self.assertEqual(self.client.put(detail, dict(self.data, version=1, weight_kg="9.20"), format="json").status_code, 200)
        self.assertEqual(GrowthAssessment.objects.count(), 2)
        history = self.client.get(reverse("assessment-history", args=[self.child.pk]))
        self.assertEqual(history.data["count"], 2)
        self.assertEqual([row["is_current"] for row in history.data["results"]], [True, False])
        self.child.sex = "M"
        self.child.save()
        self.assertIsNone(self.client.get(detail).data["assessment"])
        self.assertFalse(self.client.get(reverse("assessment-history", args=[self.child.pk])).data["results"][0]["is_current"])

    def test_engine_failure_rolls_back_measurement(self):
        with patch("children.measurement_services.assess_measurement", side_effect=GrowthUnavailable()):
            response = self.create()
        self.assertEqual(response.status_code, 503)
        self.assertFalse(Measurement.objects.exists())
        self.assertFalse(GrowthAssessment.objects.exists())

    def test_invalid_or_nonfinite_engine_output_rolls_back(self):
        for result in ({"ok": False}, {"ok": True, "engine_version": "test", "reference_version": "test", "z": float("nan")}):
            with patch("children.measurement_services.assess_measurement", return_value=result):
                self.assertEqual(self.create().status_code, 503)
            self.assertFalse(Measurement.objects.exists())

    def test_duplicate_date_rejected_and_retry_allowed(self):
        self.assertEqual(self.create().status_code, 201)
        self.assertEqual(self.create().status_code, 200)
        self.assertEqual(self.create(dict(self.data, client_uuid=str(uuid.uuid4()))).status_code, 400)
        self.assertEqual(Measurement.objects.count(), 1)

    def test_height_warning_and_trend_with_method_change(self):
        old = dict(self.data, measurement_date=str(timezone.localdate() - timedelta(days=30)))
        self.assertEqual(self.create(old).status_code, 201)
        newer = dict(self.data, client_uuid=str(uuid.uuid4()), length_height_cm="74.00", weight_kg="9.50")
        response = self.create(newer)
        self.assertEqual(response.status_code, 201)
        self.assertEqual(response.data["validation_warnings"], ["length_height_lower_than_previous_same_method"])
        trend = self.client.get(reverse("growth-trend", args=[self.child.pk]))
        self.assertEqual(trend.data["weight_change_kg"], "0.50")
        self.assertEqual(trend.data["length_height_change_cm"], "-1.00")
        detail = reverse("measurement-detail", args=[self.child.pk, response.data["id"]])
        self.assertEqual(self.client.put(detail, dict(newer, version=1, position="standing"), format="json").status_code, 200)
        trend = self.client.get(reverse("growth-trend", args=[self.child.pk]))
        self.assertIsNone(trend.data["length_height_change_cm"])

    def test_assessment_history_is_centre_scoped(self):
        self.assertEqual(self.create().status_code, 201)
        other_centre = Centre.objects.create(name="Other")
        other = Child.objects.create(centre=other_centre, name="Other", sex="M", date_of_birth=timezone.localdate())
        self.assertEqual(self.client.get(reverse("assessment-history", args=[other.pk])).status_code, 404)
        self.assertEqual(self.client.get(reverse("growth-trend", args=[other.pk])).status_code, 404)

    @override_settings(GROWTH_ASSESSMENT_ENABLED=False)
    def test_disabled_engine_preserves_explicit_null(self):
        response = self.create()
        self.assertEqual(response.status_code, 201)
        self.assertIsNone(response.data["assessment"])
        self.assertFalse(GrowthAssessment.objects.exists())


@skipUnless(find_spec("balmitr_ml") is not None, "Install the growth package for engine integration")
@override_settings(GROWTH_ASSESSMENT_ENABLED=True)
class RealAssessmentIntegrationTests(TestCase):
    def test_measurement_save_persists_real_engine_versions(self):
        worker = get_user_model().objects.create_user(username="real-engine-worker", role="aww")
        centre = Centre.objects.create(name="Synthetic")
        CentreAssignment.objects.create(user=worker, centre=centre)
        child = Child.objects.create(centre=centre, name="Synthetic", sex="F", consent_status="recorded",
                                     date_of_birth=timezone.localdate() - timedelta(days=365))
        client = APIClient()
        client.force_authenticate(worker)
        payload = {"client_uuid": str(uuid.uuid4()), "measurement_date": str(timezone.localdate()),
                   "weight_kg": "9.00", "length_height_cm": "75.00", "position": "lying", "oedema": False}
        result = client.post(reverse("measurement-list", args=[child.pk]), payload, format="json")
        self.assertEqual(result.status_code, 201)
        self.assertTrue(result.data["assessment"]["ok"])
        stored = GrowthAssessment.objects.get(measurement_id=result.data["id"])
        self.assertEqual(stored.engine_version, result.data["assessment"]["engine_version"])
        self.assertEqual(stored.reference_version, result.data["assessment"]["reference_version"])
