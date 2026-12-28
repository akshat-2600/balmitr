from datetime import date, datetime, timezone
from importlib.util import find_spec
from unittest import skipUnless

from django.core.cache import cache
from django.test import TestCase
from django.urls import reverse
from django.utils import timezone as clock
from rest_framework.test import APIClient

from accounts.models import CentreAssignment, User
from centres.models import Centre
from children.models import Child, FollowUpTask, GrowthAssessment, Intervention, Measurement, Referral, ReportJob
from children.reports import process_queue


class SupervisorTests(TestCase):
    def setUp(self):
        cache.clear()
        self.addCleanup(cache.clear)
        self.client = APIClient()
        self.user = User.objects.create_user("supervisor", role="supervisor")
        self.client.force_authenticate(self.user)
        self.centre = Centre.objects.create(name="=Synthetic")
        self.other = Centre.objects.create(name="Outside")
        self.assignment = CentreAssignment.objects.create(centre=self.centre, user=self.user)
        self.query = {"centre_id": str(self.centre.pk), "month": "2025-01"}
        self.url = reverse("analytics-centres")
        self.stamp = datetime(2025, 1, 1, tzinfo=timezone.utc)
        self.children = [self.make_child(i) for i in range(4)]
        self.first = self.children[0]
        self.visit(self.first, 1, -3)
        self.visit(self.first, 8, -2)
        self.visit(self.children[1], 3, -3.2)
        self.visit(self.children[2], 4, 0)
        self.visit(self.make_child(5, "withdrawn"), 5, -4)
        Intervention.objects.create(child=self.first, occurred_on=date(2025, 1, 5), description="private")
        for day in (None, date(2025, 1, 10)):
            FollowUpTask.objects.create(child=self.first, due_on=date(2025, 1, 9), completed_on=day, reason="private")
        referral = Referral.objects.create(child=self.first, status="attended", reason="private", destination="private")
        Referral.objects.filter(pk=referral.pk).update(created_at=self.stamp)

    def make_child(self, index, consent="recorded"):
        child = Child.objects.create(centre=self.centre, name=f"Private {index}", sex="F",
            date_of_birth=date(2024, 2, 1), consent_status=consent, consent_recorded_at=self.stamp)
        Child.objects.filter(pk=child.pk).update(created_at=self.stamp)
        return child

    def visit(self, child, day, z):
        when = date(2025, 1, day)
        visit = Measurement.objects.create(child=child, measured_by=self.user, measurement_date=when,
            weight_kg=9, length_height_cm=75, position="lying", oedema=False)
        GrowthAssessment.objects.create(measurement=visit, measurement_date=when, measurement_version=1,
            child_date_of_birth=child.date_of_birth, child_sex="F", engine_version="fixture", reference_version="fixture",
            result={"ok": True, "indicators": {key: {"z": z} for key in ("haz", "waz", "whz")}})

    def test_ambiguous_filters_rejected_before_aggregation(self):
        for url in (self.url, reverse("analytics-export")):
            for key, values in (
                ("month", ["2024-12", "2025-01"]),
                ("centre_id", [str(self.other.pk), str(self.centre.pk)]),
            ):
                with self.subTest(url=url, key=key):
                    response = self.client.get(url, {**self.query, key: values})
                    self.assertEqual(response.status_code, 400)
                    self.assertEqual(response["Cache-Control"], "private, no-store")

    @skipUnless(find_spec("balmitr_ml"), "Growth image required")
    def test_month_boundary_and_zero_denominator(self):
        # Three January visitors out of four. The fourth first visits in February.
        child = self.children[3]
        Measurement.objects.create(child=child, measured_by=self.user, measurement_date=date(2025, 2, 1),
                                   weight_kg=9, length_height_cm=75, position="lying", oedema=False)
        for month, measured, percentage in (("2025-01", 3, 75), ("2025-02", 1, 25)):
            row = self.client.get(self.url, {**self.query, "month": month}).data["results"][0]
            self.assertEqual(row["coverage"], dict(count=measured, total=4, percent=percentage))
        # February has a visit but no computed growth assessment.
        self.assertEqual(row["waz"], dict(count=0, severe=0, total=0, percent=None))

    def test_scoping_and_filter_validation(self):
        self.assertEqual(self.client.get(self.url, {"month": "2025-13"}).status_code, 400)
        self.assertEqual(self.client.get(self.url, {**self.query, "page": 0}).status_code, 400)
        foreign = {**self.query, "centre_id": str(self.other.pk)}
        self.assertEqual(self.client.get(self.url, foreign).status_code, 404)
        self.assertEqual(self.client.post(reverse("report-request"), foreign, format="json").status_code, 404)
        for role in ("aww", "caregiver", "admin"):
            actor = User.objects.create_user(role, role=role)
            CentreAssignment.objects.create(centre=self.centre, user=actor)
            self.client.force_authenticate(actor)
            self.assertEqual(self.client.get(self.url, self.query).status_code, 403)
            self.assertEqual(self.client.get(reverse("analytics-export"), self.query).status_code, 403)
            self.assertEqual(self.client.post(reverse("report-request"), self.query, format="json").status_code, 403)

    @skipUnless(find_spec("balmitr_ml"), "Growth image required")
    def test_pages_have_no_overlap(self):
        for i in range(10):
            centre = Centre.objects.create(name=f"Centre {i}")
            CentreAssignment.objects.create(user=self.user, centre=centre)
        params = {"month": "2025-01"}
        first = self.client.get(self.url, params).data
        second = self.client.get(self.url, dict(params, page=first["next_page"])).data
        self.assertEqual(len(first["results"]), 10)
        self.assertIsNone(second["next_page"])
        ids = {r["centre_id"] for r in first["results"] + second["results"]}
        self.assertEqual(len(ids), 11)
        self.assertNotIn(str(self.other.pk), ids)

    @skipUnless(find_spec("balmitr_ml"), "Growth image required")
    def test_withdrawal_invalidates_both_documents(self):
        urls = []
        for data in [self.query, dict(self.query, child_id=str(self.first.pk))]:
            reply = self.client.post(reverse("report-request"), data, format="json")
            process_queue()
            url = reverse("report-download", args=[reply.data["id"]])
            self.assertEqual(self.client.get(url).status_code, 200)
            urls.append(url)
        Child.objects.filter(pk=self.first.pk).update(consent_status="withdrawn")
        for url in urls:
            self.assertEqual(self.client.get(url).status_code, 404)

    @skipUnless(find_spec("balmitr_ml"), "Growth image required")
    def test_hand_counts_export_and_stale_result(self):
        rows = self.client.get(self.url, {"month": "2025-01"}).data["results"]
        self.assertEqual(len(rows), 1)
        row = rows[0]
        self.assertEqual(row["coverage"]["percent"], 75)
        self.assertEqual(row["waz"], dict(count=1, total=3, severe=1, percent=33.33))
        self.assertEqual(row["follow_up"]["percent"], 50)
        self.assertEqual(row["referrals"]["percent"], 100)
        self.assertEqual(row["interventions"]["mean_waz_change"], 1)
        data = self.client.get(reverse("analytics-export"), self.query)
        self.assertIn(b"'=Synthetic", data.content)
        self.assertNotIn(b"Private", data.content)
        Measurement.objects.filter(child=self.first).update(version=2)
        self.assertEqual(self.client.get(self.url, self.query).data["results"][0]["haz"]["total"], 2)

    @skipUnless(find_spec("balmitr_ml"), "Growth image required")
    def test_pdf_content_expiry_and_access(self):
        for child, expected in [(None, b"Measured / eligible: 3/4"), (self.first, b"2025-01-08 | 9.00 | 75.00")]:
            data = self.query.copy()
            if child:
                data["child_id"] = str(child.pk)
            reply = self.client.post(reverse("report-request"), data, format="json")
            self.assertEqual(reply.status_code, 202)
            self.assertIsNone(reply.data["download"])
            process_queue()
            status = self.client.get(reverse("report-status", args=[reply.data["id"]]))
            self.assertEqual(status.data["state"], "ready")
            url = status.data["download"]
            pdf = self.client.get(url)
            self.assertTrue(pdf.content.startswith(b"%PDF-"))
            self.assertIn(expected, pdf.content)
            self.assertNotIn(b"Private 0", pdf.content)
            self.assertIn("no-store", pdf["Cache-Control"])
        second = User.objects.create_user("second", role="supervisor")
        CentreAssignment.objects.create(user=second, centre=self.centre)
        self.client.force_authenticate(second)
        self.assertEqual(self.client.get(url).status_code, 404)
        self.client.force_authenticate(self.user)
        self.assignment.delete()
        self.assertEqual(self.client.get(url).status_code, 404)
        CentreAssignment.objects.create(user=self.user, centre=self.centre)
        ReportJob.objects.update(expires_at=clock.now())
        self.assertEqual(self.client.get(url).status_code, 404)
