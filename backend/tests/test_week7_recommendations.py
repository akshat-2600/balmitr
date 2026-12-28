from datetime import timedelta

from django.contrib.auth import get_user_model
from django.test import TestCase
from django.urls import reverse
from django.utils import timezone
from rest_framework.test import APIClient

from accounts.models import CentreAssignment
from centres.models import Centre
from children.models import Child
from children.recommendation_service import RecommendationUnavailable, recommend_from_assessment


class RecommendationBoundaryTests(TestCase):
    def setUp(self):
        users = get_user_model()
        self.worker = users.objects.create_user(username="week7-worker", role="aww")
        self.other_worker = users.objects.create_user(username="week7-other", role="aww")
        centre = Centre.objects.create(name="Synthetic centre")
        CentreAssignment.objects.create(user=self.worker, centre=centre)
        child = Child.objects.create(centre=centre, name="Synthetic", sex="F",
                                     date_of_birth=timezone.localdate() - timedelta(days=365))
        self.url = reverse("child-recommendations", args=[child.pk])
        self.client = APIClient()

    def test_authentication_and_centre_scope(self):
        self.assertEqual(self.client.get(self.url).status_code, 401)
        self.client.force_authenticate(self.other_worker)
        self.assertEqual(self.client.get(self.url).status_code, 404)
        self.client.force_authenticate(self.worker)
        response = self.client.get(self.url)
        self.assertEqual(response.status_code, 503)
        self.assertEqual(response["Cache-Control"], "private, no-store")

    def test_unreviewed_or_missing_inputs_are_never_sent_to_engine(self):
        valid = {"result": {"ok": True}, "foods": [{"reviewed": True}],
                 "rules": {"provisional": False}, "preferences": {"exclude_allergens": []}}
        for change in ({"result": {"ok": False}}, {"rules": {"provisional": True}},
                       {"foods": [{"reviewed": False}]}, {"foods": []}, {"preferences": {}},
                       {"preferences": {"exclude_allergens": None}},
                       {"preferences": {"exclude_allergens": [], "age_months": 99}}):
            with self.subTest(change=change), self.assertRaises(RecommendationUnavailable):
                recommend_from_assessment(**(valid | change))
