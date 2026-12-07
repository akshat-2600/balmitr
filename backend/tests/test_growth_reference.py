from datetime import timedelta
from decimal import Decimal
from importlib.util import find_spec
from unittest import skipUnless
from unittest.mock import patch

from django.contrib.auth import get_user_model
from django.test import TestCase
from django.urls import reverse
from django.utils import timezone
from rest_framework.test import APIClient

from accounts.models import CentreAssignment
from centres.models import Centre
from children.growth_service import GrowthUnavailable, assess_measurement, reference_curves
from children.models import Child, Measurement


class GrowthReferencePermissionsTests(TestCase):
    def setUp(self):
        users = get_user_model()
        self.worker = users.objects.create_user(username="growth-worker", role="aww")
        self.unassigned = users.objects.create_user(username="growth-unassigned", role="aww")
        self.caregiver = users.objects.create_user(username="growth-caregiver", role="caregiver")
        self.centre = Centre.objects.create(name="Synthetic")
        CentreAssignment.objects.create(user=self.worker, centre=self.centre)
        self.client = APIClient()
        self.url = reverse("growth-reference-curves")
        self.params = {"indicator": "wfa", "sex": "F"}

    def test_authentication_assignment_and_input_validation(self):
        self.assertEqual(self.client.get(self.url, self.params).status_code, 401)
        self.client.force_authenticate(self.unassigned)
        self.assertEqual(self.client.get(self.url, self.params).status_code, 403)
        self.client.force_authenticate(self.caregiver)
        self.assertEqual(self.client.get(self.url, self.params).status_code, 403)
        self.client.force_authenticate(self.worker)
        for invalid in ({"indicator": "unknown", "sex": "F"}, {"indicator": "wfa", "sex": "other"},
                        {"indicator": "wfa", "sex": "F", "page": "0"}):
            self.assertEqual(self.client.get(self.url, invalid).status_code, 400)

    def test_unavailable_data_fails_closed(self):
        self.client.force_authenticate(self.worker)
        with patch("children.growth_views.reference_curves", side_effect=GrowthUnavailable()):
            response = self.client.get(self.url, self.params)
        self.assertEqual(response.status_code, 503)
        self.assertEqual(response.data, {"detail": "Growth reference data is unavailable."})


@skipUnless(find_spec("balmitr_ml") is not None, "Install the growth package for reference integration tests")
class InstalledGrowthIntegrationTests(TestCase):
    def test_curves_use_sex_specific_table_and_preserve_units(self):
        from balmitr_ml.reference import load_table

        for sex in ("M", "F"):
            result = reference_curves("wfa", sex, 1)
            table = load_table("who2006", "wfa", sex)
            self.assertEqual(result["points"][0]["x"], table.min_key())
            self.assertAlmostEqual(result["points"][0]["sd"]["0"], table.get(table.min_key())[1], places=5)
            self.assertEqual((result["x_unit"], result["y_unit"]), ("days", "kg"))
            self.assertEqual(len(result["table_sha256"]), 64)
            self.assertEqual(result["next_page"], 2)
        length = reference_curves("wfl", "M", 1)
        self.assertEqual((length["x_unit"], length["y_unit"]), ("cm", "kg"))

    def test_adapter_accepts_database_decimals_without_persisting_assessment(self):
        user = get_user_model().objects.create_user(username="growth-test")
        centre = Centre.objects.create(name="Synthetic")
        child = Child.objects.create(centre=centre, name="Synthetic", sex="F", date_of_birth=timezone.localdate() - timedelta(days=365))
        measurement = Measurement(child=child, measured_by=user, measurement_date=timezone.localdate(),
                                  weight_kg=Decimal("9.00"), length_height_cm=Decimal("75.00"),
                                  position="lying", oedema=False)
        result = assess_measurement(measurement)
        self.assertTrue(result["ok"])
        self.assertEqual(set(result["indicators"]), {"waz", "haz", "whz", "baz"})
        self.assertEqual(result["reference_checksums"]["wfa"], reference_curves("wfa", "F", 1)["table_sha256"])
        self.assertEqual(result["reference_checksums"]["wfl"], reference_curves("wfl", "F", 1)["table_sha256"])
        self.assertEqual(Measurement.objects.count(), 0)

    def test_assigned_worker_receives_real_paginated_curves(self):
        worker = get_user_model().objects.create_user(username="growth-api-worker", role="aww")
        centre = Centre.objects.create(name="Synthetic")
        CentreAssignment.objects.create(user=worker, centre=centre)
        client = APIClient()
        client.force_authenticate(worker)
        response = client.get(reverse("growth-reference-curves"), {"indicator": "lhfa", "sex": "F"})
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.data["indicator"], "lhfa")
        self.assertEqual(response.data["y_unit"], "cm")
        self.assertEqual(len(response.data["points"]), 100)
