from datetime import timedelta
import hashlib
import json
from io import StringIO
from tempfile import TemporaryDirectory
from importlib.util import find_spec
from unittest import skipUnless
from unittest.mock import patch
from pathlib import Path
from subprocess import TimeoutExpired

from django.contrib.auth import get_user_model
from django.core.management import call_command
from django.test import TestCase, override_settings
from django.urls import reverse
from django.utils import timezone
from rest_framework.test import APIClient

from accounts.models import CentreAssignment
from centres.models import Centre
from children.models import Child, GrowthAssessment, Measurement, RiskAssessment
from children.risk_registry import Artifact, REGISTRY, shadow_level


@override_settings(RISK_PREVIEW_ENABLED=True)
class RiskTests(TestCase):
    def test_missing_and_timed_out_artifacts(self):
        visits = [("2026-01-01", {"indicators": {k: {"z": 0} for k in ("waz", "haz", "whz")}})]
        self.assertEqual(shadow_level("absent", visits), "unavailable")
        with patch.dict(REGISTRY, {"fixture": Artifact("fixture", Path("/fixture.joblib"), "0" * 64)}):
            with patch("children.risk_registry.subprocess.run", side_effect=TimeoutExpired("worker", 2)):
                self.assertEqual(shadow_level("fixture", visits), "unavailable")

    def setUp(self):
        self.client = APIClient()
        self.user = get_user_model().objects.create_user(username="worker", role="aww")
        self.client.force_authenticate(self.user)
        self.centre = Centre.objects.create(name="Synthetic")
        self.assignment = CentreAssignment.objects.create(user=self.user, centre=self.centre)
        self.child = Child.objects.create(centre=self.centre, name="Test", sex="F",
                                          date_of_birth=timezone.localdate() - timedelta(days=500),
                                          consent_status="recorded", consent_recorded_at=timezone.now())
        self.detail = reverse("child-risk", args=[self.child.pk])
        self.url = reverse("centre-risk", args=[self.centre.pk])

    def test_scope_and_consent(self):
        self.child.consent_status = "pending"
        self.child.save()
        self.assertEqual(self.client.get(self.detail).status_code, 404)
        self.assertEqual(self.client.get(self.url).data["count"], 0)
        self.assignment.delete()
        self.assertEqual(self.client.get(self.url).status_code, 404)

    @override_settings(RISK_PREVIEW_ENABLED=False)
    def test_disabled_and_invalid_filter(self):
        self.assertEqual(self.client.get(self.url).status_code, 503)
        self.assertEqual(self.client.get(self.url, {"level": "fake"}).status_code, 400)

    @skipUnless(find_spec("balmitr_ml"), "requires growth image")
    def test_pages_and_filters(self):
        Child.objects.bulk_create([
            Child(centre=self.centre, name=f"Example {i}", sex="F", date_of_birth=self.child.date_of_birth,
                  consent_status="recorded", consent_recorded_at=timezone.now()) for i in range(50)
        ])
        first = self.client.get(self.url).data
        second = self.client.get(self.url, {"page": 2}).data
        self.assertEqual(first["count"], 51)
        self.assertEqual(first["snapshot"], second["snapshot"])
        self.assertEqual(len({r["child_id"] for r in first["results"] + second["results"]}), 51)
        self.assertEqual(self.client.get(self.url, {"level": "low"}).data["count"], 0)
        self.assertEqual(self.client.get(self.url, {"measured_before": "2026-01-01"}).data["count"], 0)

    @skipUnless(find_spec("balmitr_ml"), "requires growth image")
    def test_missing_model_and_stale_assessment(self):
        self.assertEqual(self.client.get(self.detail).data["level"], "unknown")
        day = timezone.localdate()
        visit = Measurement.objects.create(child=self.child, measured_by=self.user, measurement_date=day,
                                           weight_kg=10, length_height_cm=80, position="lying", oedema=False)
        GrowthAssessment.objects.create(
            measurement=visit, measurement_version=visit.version, measurement_date=day,
            child_date_of_birth=self.child.date_of_birth, child_sex="F", engine_version="test",
            reference_version="test", result={"ok": True, "measurement": {"weight_kg": 10, "length_height_cm_used": 80},
            "indicators": {key: {"status": "stunted" if key == "haz" else "normal", "z": 0}
                           for key in ("waz", "haz", "whz")}})
        call_command("recompute_risk", centre=self.centre.pk)
        self.assertFalse(RiskAssessment.objects.exists())
        call_command("recompute_risk", centre=self.centre.pk, apply=True)
        self.assertEqual(RiskAssessment.objects.get().level, "watch")
        page = self.client.get(self.url, {"level": "watch"})
        self.assertEqual(page["Cache-Control"], "private, no-store")
        row = page.data["results"][0]
        self.assertEqual(row["method"], "rules")
        self.assertTrue(row["model_version"])
        self.assertEqual(row["explanation"]["factors"][0]["code"], "stunted")
        from balmitr_ml.visit_forecast import FEATURES, VERSION
        fixture = json.dumps(dict(version=VERSION, features=FEATURES, weights=[0, 0, 0], intercept=0)).encode()
        output = StringIO()
        with TemporaryDirectory() as folder:
            path = Path(folder) / "fixture.json"
            path.write_bytes(fixture)
            with patch("children.management.commands.evaluate_visit_forecast.MODEL_PATH", path):
                call_command("evaluate_visit_forecast", centre=self.centre.pk,
                             sha256=hashlib.sha256(fixture).hexdigest(), stdout=output)
        self.assertIn("scored 1", output.getvalue())
        self.assertEqual(RiskAssessment.objects.get().method, "rules")
        visit.version += 1
        visit.save()
        self.assertEqual(self.client.get(self.detail).data["level"], "unknown")
