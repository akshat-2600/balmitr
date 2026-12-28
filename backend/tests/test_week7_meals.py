import json
from datetime import timedelta
from importlib.util import find_spec
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest import skipUnless
from uuid import uuid4

from django.contrib.auth import get_user_model
from django.core.cache import cache
from django.core.management import call_command
from django.core.management.base import CommandError
from django.test import TestCase
from django.urls import reverse
from django.utils import timezone
from rest_framework.test import APIClient

from accounts.models import CentreAssignment
from centres.models import Centre
from children.models import Child, GrowthAssessment, Measurement, RecommendationFeedback
from foods.models import FoodItem, Recipe, RecipeIngredient


class MealTests(TestCase):
    def setUp(self):
        self.temp = TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.path = Path(self.temp.name) / "synthetic.json"
        self.rules = {
            "provisional": False, "version": "test-1", "source": "Synthetic fixture",
            "min_age_months_for_foods": 6, "max_measurement_age_days": 2,
            "meal_pattern": ["fruit"], "slots": {"fruit": ["fruit"]},
            "tag_text": {}, "priority_tags": {}, "deprioritise_tags_for_overweight": [],
        }
        self.path.write_text(json.dumps(self.rules), encoding="utf-8")
        override = self.settings(RECOMMENDATION_RULES_PATH=str(self.path))
        override.enable()
        self.addCleanup(override.disable)
        self.client = APIClient()
        self.worker = get_user_model().objects.create_user(username="synthetic", role="aww")
        centre = Centre.objects.create(name="Test")
        self.assignment = CentreAssignment.objects.create(user=self.worker, centre=centre)
        self.client.force_authenticate(self.worker)
        today = timezone.localdate()
        self.child = Child.objects.create(centre=centre, name="Test", sex="F", consent_status="recorded",
                                          consent_recorded_at=timezone.now(), date_of_birth=today - timedelta(days=500))
        self.measurement = Measurement.objects.create(child=self.child, measured_by=self.worker, measurement_date=today,
                                                      weight_kg=10, length_height_cm=80, position="lying", oedema=False)
        self.assessment = GrowthAssessment.objects.create(
            measurement=self.measurement, measurement_version=1, measurement_date=today,
            child_date_of_birth=self.child.date_of_birth, child_sex="F", engine_version="test",
            reference_version="test", result={"ok": True, "warnings": [], "age_days": 500, "age_months": 16,
            "overall": "normal", "indicators": {key: {"status": "normal"} for key in ("waz", "haz", "whz")}})
        for name, allergens in (("one", []), ("two", ["test-tag"])):
            food = FoodItem.objects.create(food_id=name, name_en=name, group="fruit", diet="veg",
                                           min_age_months=6, seasons=["all"], price_band="low",
                                           reviewed=True, allergens=allergens)
            recipe = Recipe.objects.create(name_en=name, steps="Synthetic steps", min_age_months=6, reviewed=True)
            RecipeIngredient.objects.create(recipe=recipe, food=food)
        self.url = reverse("child-recommendations", args=[self.child.pk])
        self.feedback = reverse("child-recommendation-feedback", args=[self.child.pk])
        options = self.client.get(self.url)
        self.assertEqual(options.status_code, 200)
        self.assertEqual(options["Cache-Control"], "private, no-store")
        self.data = {"context": options.data["context"], "diet": "veg", "confirmed": True,
                     "exclude_allergens": ["test-tag"]}

    def submit(self, **changes):
        return self.client.post(self.url, self.data | changes, format="json")

    @skipUnless(find_spec("balmitr_ml"), "Requires the growth Docker image")
    def test_synced_visit_replaces_meal_context_and_requires_fresh_confirmation(self):
        yesterday = timezone.localdate() - timedelta(days=1)
        self.measurement.measurement_date = yesterday
        self.measurement.save()
        self.assessment.measurement_date = yesterday
        self.assessment.result["age_days"] = 499
        self.assessment.save()
        old = self.client.get(self.url).data["context"]
        previous = self.submit(context=old).data["receipt"]
        operation = {
            "operation_id": str(uuid4()), "entity_client_uuid": str(uuid4()),
            "operation_type": "CREATE", "entity_type": "measurement", "payload_version": 1,
            "child_id": str(self.child.pk),
            "payload": {"measurement_date": str(timezone.localdate()), "weight_kg": "10.00",
                        "length_height_cm": "80.00", "position": "lying", "oedema": False},
        }
        with self.settings(GROWTH_ASSESSMENT_ENABLED=True, RISK_PREVIEW_ENABLED=False):
            response = self.client.post(reverse("sync-push"), {
                "centre_id": str(self.child.centre_id), "operations": [operation],
            }, format="json")
        result = response.data["results"][0]
        self.assertEqual(result["derived"]["recommendations"], "confirmation_required")
        self.assertEqual(self.submit(context=old).status_code, 409)
        current = self.client.get(self.url).data["context"]
        fresh = self.submit(context=current)
        self.assertEqual(fresh.status_code, 200)
        self.assertNotEqual(fresh.data["receipt"], previous)
        self.assertEqual([row["name"] for row in fresh.data["picks"]], ["one"])

    def test_setup_checks_reviewed_rules_separately_from_foods(self):
        output = StringIO()
        call_command("check_meal_setup", stdout=output)
        self.assertIn("Reviewed foods: 2", output.getvalue())
        FoodItem.objects.update(reviewed=False)
        call_command("check_meal_setup", "--rules-only", stdout=output)
        with self.assertRaisesMessage(CommandError, "No reviewed foods"):
            call_command("check_meal_setup", stdout=output)
        self.assertFalse(FoodItem.objects.filter(reviewed=True).exists())

    def test_setup_rejects_missing_or_invalid_rule_metadata(self):
        for change in ({"provisional": True}, {"version": ""}, {"source": " "},
                       {"max_measurement_age_days": -1}, {"slots": {"fruit": ["invalid"]}}):
            with self.subTest(change=change):
                self.path.write_text(json.dumps(self.rules | change), encoding="utf-8-sig")
                with self.assertRaises(CommandError):
                    call_command("check_meal_setup", "--rules-only")
                self.assertEqual(self.client.get(self.url).status_code, 503)

    def test_malformed_requests_return_structured_errors(self):
        for url in (self.url, self.feedback):
            for data in ({}, ["invalid"], {"unexpected": "field"}):
                with self.subTest(url=url, data=data):
                    response = self.client.post(url, data, format="json")
                    self.assertEqual(response.status_code, 400)
                    self.assertIn("non_field_errors", response.data)
                    self.assertEqual(response["Cache-Control"], "private, no-store")

    def test_input_and_access(self):
        for changes in ({"confirmed": False}, {"confirmed": "true"}, {"age": 7}, {"diet": "unknown"},
                        {"exclude_allergens": ["unknown"]}, {"exclude_allergens": [1]}):
            self.assertEqual(self.submit(**changes).status_code, 400)
        self.assignment.delete()
        self.assertEqual(self.submit().status_code, 404)
        self.assertEqual(self.client.post(self.feedback, {}, format="json").status_code, 404)

    def test_rule_and_assessment_changes(self):
        self.path.write_text(json.dumps(self.rules | {"provisional": True}), encoding="utf-8")
        self.assertEqual(self.submit().status_code, 503)
        self.path.write_text(json.dumps(self.rules | {"version": "test-2"}), encoding="utf-8")
        self.assertEqual(self.submit().status_code, 409)
        self.measurement.version += 1
        self.measurement.save()
        self.assertEqual(self.submit().status_code, 503)

    def test_unsupported_growth_result(self):
        self.assessment.result["overall"] = "SAM"
        self.assessment.save()
        self.assertEqual(self.submit().status_code, 503)

    @skipUnless(find_spec("balmitr_ml"), "Run the growth Docker image for engine integration")
    def test_named_portion_only_for_matching_band(self):
        from foods.models import HouseholdPortion
        food = FoodItem.objects.get(food_id="one")
        food.name_hi = "परीक्षण"
        food.save()
        portion = HouseholdPortion.objects.create(food=food, min_months=6, max_months=23,
            portion_en="Example", portion_hi="उदाहरण", source="https://example.org/test",
            reviewer="Test fixture", reviewed=True)
        result = self.submit(context=self.client.get(self.url).data["context"]).data
        self.assertEqual(result["recommender_version"], "0.2")
        self.assertEqual(result["picks"][0]["name_hi"], food.name_hi)
        self.assertEqual(result["picks"][0]["household_portion"]["hi"], "उदाहरण")
        portion.reviewed = False
        portion.save()
        result = self.submit(context=self.client.get(self.url).data["context"]).data
        self.assertIsNone(result["picks"][0]["household_portion"])

    @skipUnless(find_spec("balmitr_ml"), "Run the growth Docker image for engine integration")
    def test_engine_filter_recipes_cache_feedback_and_revocation(self):
        response = self.submit()
        self.assertEqual(response.status_code, 200)
        self.assertEqual([x["name"] for x in response.data["picks"]], ["one"])
        self.assertEqual([r["name"] for r in response.data["recipes"]], ["one"])
        self.assertEqual(self.submit().data["receipt"], response.data["receipt"])
        self.assertEqual(len(self.submit(exclude_allergens=[]).data["picks"]), 2)
        rating = {"receipt": response.data["receipt"], "helpful": True}
        for choice in (True, False):
            self.assertEqual(self.client.post(self.feedback, rating | {"helpful": choice}, format="json").status_code, 204)
        self.assertFalse(RecommendationFeedback.objects.get().helpful)
        cache.delete("meal-receipt:" + rating["receipt"])
        self.assertEqual(self.client.post(self.feedback, rating, format="json").status_code, 409)
        self.child.consent_status = "withdrawn"
        self.child.save()
        self.assertEqual(self.submit().status_code, 503)

    @skipUnless(find_spec("balmitr_ml"), "Run the growth Docker image for engine integration")
    def test_review_withdrawal_invalidates_cached_result(self):
        self.assertEqual(self.submit().status_code, 200)
        FoodItem.objects.filter(food_id="one").update(reviewed=False)
        self.assertEqual(self.submit().status_code, 409)
        self.data["context"] = self.client.get(self.url).data["context"]
        self.assertEqual(self.submit().status_code, 503)
