from datetime import timedelta
from importlib.util import find_spec
from unittest import skipUnless
from uuid import uuid4

from django.contrib.auth import get_user_model
from django.core.management import call_command, CommandError
from django.test import TestCase, override_settings
from django.urls import reverse
from django.utils import timezone
from rest_framework.test import APIClient

from accounts.models import AuditEvent, CentreAssignment
from centres.models import Centre
from children.models import Child, FollowUpTask, GrowthAssessment, Measurement, Referral


@override_settings(RISK_PREVIEW_ENABLED=True)
class CareTests(TestCase):
    def setUp(self):
        self.today = timezone.localdate()
        self.worker = get_user_model().objects.create_user(username="worker9", role="aww")
        self.client = APIClient()
        self.client.force_authenticate(self.worker)
        self.centre = Centre.objects.create(name="Synthetic")
        self.assignment = CentreAssignment.objects.create(user=self.worker, centre=self.centre)
        self.child = Child.objects.create(centre=self.centre, name="Synthetic", sex="F",
                                          date_of_birth=self.today - timedelta(days=500),
                                          consent_status="recorded", consent_recorded_at=timezone.now())

    def post(self, resource, **fields):
        return self.client.post(reverse(resource + "-list"),
                                {"child_id": str(self.child.pk), **fields}, format="json")

    def task(self, days=0):
        result = self.post("follow-up-task", reason="Synthetic", due_on=str(self.today + timedelta(days=days)))
        self.assertEqual(result.status_code, 201, result.data)
        return reverse("follow-up-task-detail", args=[result.data["id"]])

    def test_due_filters_and_completion(self):
        url = reverse("follow-up-task-list")
        today = self.task()
        self.task(-1)
        self.task(1)
        for bucket in ("due", "overdue", "upcoming"):
            self.assertEqual(self.client.get(url, {"bucket": bucket}).data["count"], 1)
        self.assertEqual(self.client.get(url, {"bucket": "invalid"}).status_code, 400)
        edit = {"completed_on": str(self.today), "version": 1}
        self.assertEqual(self.client.patch(today, edit, format="json").status_code, 200)
        self.assertEqual(self.client.get(url, {"bucket": "completed"}).data["count"], 1)
        self.assertEqual(self.client.get(url, {"bucket": "due"}).data["count"], 0)
        self.assertEqual(self.client.patch(today, edit, format="json").status_code, 409)
        self.assertEqual(self.client.delete(today).status_code, 405)

    def test_referral_lifecycle(self):
        fields = dict(reason="Synthetic", destination="Test")
        self.assertEqual(self.post("referral", **fields, status="closed").status_code, 400)
        response = self.post("referral", **fields)
        self.assertEqual(response.status_code, 201, response.data)
        url = reverse("referral-detail", args=[response.data["id"]])
        for version, target, expected in [
            (1, "attended", 400), (1, "referred", 200), (2, "created", 400),
            (2, "closed", 400), (2, "attended", 200), (3, "closed", 200), (4, "created", 400),
        ]:
            reply = self.client.patch(url, {"status": target, "version": version}, format="json")
            self.assertEqual(reply.status_code, expected, reply.data)
        self.assertEqual(Referral.objects.get().status, "closed")
        self.assertEqual(AuditEvent.objects.filter(entity_id=Referral.objects.get().pk).count(), 4)

    def test_visit_offline_uuid_and_validation(self):
        fields = dict(id=str(uuid4()), visited_on=str(self.today), observations="Observed", counselling="Given")
        response = self.post("home-visit", **fields)
        self.assertEqual(response.status_code, 201, response.data)
        self.assertEqual(response.data["id"], fields["id"])
        self.assertEqual(self.post("home-visit", **fields).status_code, 409)
        url = reverse("home-visit-detail", args=[fields["id"]])
        for change in [{"notes": "missing version"}, {"version": 1, "child_id": str(uuid4())},
                       {"version": 1, "visited_on": str(self.today + timedelta(days=1))}]:
            self.assertEqual(self.client.patch(url, change, format="json").status_code, 400)
        edit = self.client.patch(url, {"version": 1, "notes": "Updated"}, format="json")
        self.assertEqual(edit.data["version"], 2)
        self.assertEqual(self.post("intervention", occurred_on=str(self.today), description=" ").status_code, 400)

    def test_rejected_fields_return_field_errors_without_writing(self):
        fields = dict(visited_on=str(self.today), observations="Observed", counselling="Given")
        rejected = self.post("home-visit", **fields, version=4)
        self.assertEqual(rejected.status_code, 400)
        self.assertIn("version", rejected.data)
        self.assertEqual(self.client.get(reverse("home-visit-list")).data["count"], 0)

        created = self.post("home-visit", **fields)
        self.assertEqual(created.status_code, 201)
        url = reverse("home-visit-detail", args=[created.data["id"]])
        for field in ("child_id", "id", "created_at", "unknown_field"):
            with self.subTest(field=field):
                change = {"version": 1, "notes": "Must not persist", field: str(uuid4())}
                response = self.client.patch(url, change, format="json")
                self.assertEqual(response.status_code, 400)
                self.assertEqual(response.json(), {field: ["Unexpected or immutable field."]})
        self.assertEqual(self.client.get(url).data, created.data)

    def test_revocation_and_consent(self):
        url = self.task()
        self.assertEqual(self.client.get(url)["Cache-Control"], "private, no-store")
        self.child.consent_status = "withdrawn"
        self.child.save()
        self.assertEqual(self.client.get(url).status_code, 404)
        self.assertEqual(self.post("referral", reason="Test", destination="Test").status_code, 404)
        self.child.consent_status = "recorded"
        self.child.save()
        self.assignment.delete()
        self.assertEqual(self.client.get(url).status_code, 404)
        self.assertEqual(self.client.get(reverse("follow-up-task-list")).data["count"], 0)
        self.assertEqual(self.client.patch(url, {"version": 1, "reason": "X"}, format="json").status_code, 404)

    def test_supervisor_read_only(self):
        url = self.task()
        self.worker.role = "supervisor"
        self.assertEqual(self.client.get(url).status_code, 200)
        self.assertEqual(self.client.patch(url, {"version": 1, "reason": "X"}, format="json").status_code, 403)
        self.assertEqual(self.post("referral", reason="Test", destination="Test").status_code, 403)

    def assessment(self, days_ago, z):
        day = self.today - timedelta(days=days_ago)
        visit = Measurement.objects.create(child=self.child, measured_by=self.worker, measurement_date=day,
                                           weight_kg=10, length_height_cm=80, position="lying", oedema=False)
        GrowthAssessment.objects.create(
            measurement=visit, measurement_version=visit.version, measurement_date=day,
            child_date_of_birth=self.child.date_of_birth, child_sex="F", engine_version="fixture",
            reference_version="fixture", result={
                "ok": True, "reference_version": "fixture",
                "measurement": {"weight_kg": 10, "length_height_cm_used": 80, "oedema": False},
                "indicators": {key: {"status": "stunted" if key == "haz" else "normal",
                                     "reference": "fixture", "z": z if key == "haz" else 0}
                               for key in ("waz", "haz", "whz")},
            })
        return visit

    @skipUnless(find_spec("balmitr_ml"), "requires growth image")
    def test_outcome_ignores_stale_results(self):
        result = self.post("intervention", occurred_on=str(self.today - timedelta(days=15)), description="Fixture")
        url = reverse("intervention-outcome", args=[result.data["id"]])
        self.assertEqual(self.client.get(url).data["status"], "insufficient_data")
        self.assessment(30, -2.8)
        visit = self.assessment(0, -2.4)
        self.assertEqual(self.client.get(url).data["z_change"]["haz"], 0.4)
        visit.version += 1
        visit.save()
        self.assertEqual(self.client.get(url).data["status"], "unusable_assessment")
        self.assignment.delete()
        self.assertEqual(self.client.get(url).status_code, 404)

    @override_settings(DEBUG=False)
    def test_synthetic_flag_rejected_outside_debug(self):
        with self.assertRaises(CommandError):
            call_command("recompute_risk", centre=self.centre.pk, apply=True, synthetic_follow_ups=True)

    @skipUnless(find_spec("balmitr_ml"), "requires growth image")
    @override_settings(DEBUG=True)
    def test_risk_scheduling_is_opt_in_and_repeat_safe(self):
        self.assessment(0, -2.4)
        self.client.get(reverse("child-risk", args=[self.child.pk]))
        call_command("recompute_risk", centre=self.centre.pk, synthetic_follow_ups=True)
        call_command("recompute_risk", centre=self.centre.pk, apply=True)
        self.assertFalse(FollowUpTask.objects.exists())
        for _ in range(2):
            call_command("recompute_risk", centre=self.centre.pk, apply=True, synthetic_follow_ups=True)
        task = FollowUpTask.objects.get()
        self.assertTrue(task.provisional)
        self.assertEqual(task.due_on, self.today + timedelta(days=7))
        task.completed_on = self.today
        task.save()
        call_command("recompute_risk", centre=self.centre.pk, apply=True, synthetic_follow_ups=True)
        self.assertEqual(FollowUpTask.objects.get().completed_on, self.today)
