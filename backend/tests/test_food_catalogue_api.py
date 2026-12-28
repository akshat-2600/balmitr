from decimal import Decimal

from django.contrib.auth import get_user_model
from django.test import TestCase
from django.urls import reverse
from rest_framework.test import APIClient

from accounts.models import CentreAssignment
from centres.models import Centre
from foods.models import FoodItem


class FoodCatalogueApiTests(TestCase):
    def setUp(self):
        users = get_user_model()
        self.worker = users.objects.create_user(username="catalogue-worker", role="aww")
        self.other = users.objects.create_user(username="catalogue-other", role="aww")
        centre = Centre.objects.create(name="Synthetic")
        CentreAssignment.objects.create(user=self.worker, centre=centre)
        self.client = APIClient()
        self.url = reverse("food-catalogue")
        self.food = FoodItem.objects.create(food_id="synthetic", name_en="Synthetic", group="fruit", diet="veg",
                                            min_age_months=6, seasons=["all"], price_band="low", reviewed=False)

    def test_scope_review_version_and_empty_snapshot(self):
        self.assertEqual(self.client.get(self.url).status_code, 401)
        self.client.force_authenticate(self.other)
        self.assertEqual(self.client.get(self.url).status_code, 403)
        self.client.force_authenticate(self.worker)
        empty = self.client.get(self.url)
        self.assertEqual(empty.status_code, 200)
        self.assertEqual(empty.data["results"], [])
        self.food.reviewed = True
        self.food.protein_g_100g = Decimal("1.200")
        self.food.nutrient_source = "Synthetic source"
        self.food.save()
        response = self.client.get(self.url)
        self.assertEqual(response.status_code, 200)
        self.assertNotEqual(response.data["version"], empty.data["version"])
        self.assertEqual(response.data["results"][0]["nutrients"][0]["amount_per_100g"], "1.200")
        self.assertEqual(response["Cache-Control"], "private, no-store")
        self.assertEqual(response.data["version"], self.client.get(self.url).data["version"])

    def test_invalid_reviewed_data_is_unavailable(self):
        self.client.force_authenticate(self.worker)
        self.food.reviewed = True
        self.food.protein_g_100g = Decimal("1")
        self.food.nutrient_source = ""
        self.food.save()
        self.assertEqual(self.client.get(self.url).status_code, 503)
