import csv
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory

from django.contrib.auth import get_user_model
from django.core.exceptions import ValidationError
from django.core.management import call_command
from django.core.management.base import CommandError
from django.test import TestCase
from django.urls import reverse

from foods.management.commands.import_foods import REQUIRED
from foods.models import FoodItem, Recipe


class FoodImportTests(TestCase):
    def setUp(self):
        self.directory = TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.path = Path(self.directory.name) / "foods.csv"
        self.row = dict.fromkeys(REQUIRED, "")
        self.row.update(food_id="sample", name_en="Synthetic food", name_hi="नमूना", group="fruit",
                        diet="veg", min_age_months="6", season="all", price_band="low", reviewed="false")

    def write(self, *rows):
        with self.path.open("w", encoding="utf-8", newline="") as stream:
            writer = csv.DictWriter(stream, fieldnames=sorted(REQUIRED))
            writer.writeheader()
            writer.writerows(rows)

    def run_import(self, apply=False):
        return call_command("import_foods", str(self.path), apply=apply, stdout=StringIO())

    def test_dry_run_and_idempotent_import_preserves_unicode(self):
        self.write(self.row)
        self.run_import()
        self.assertEqual(FoodItem.objects.count(), 0)
        self.run_import(True)
        self.run_import(True)
        item = FoodItem.objects.get(food_id="sample")
        self.assertEqual(item.name_hi, "नमूना")
        self.assertFalse(item.reviewed)
        self.assertIsNone(item.energy_kcal_100g)

    def test_invalid_rows_and_missing_nutrient_source_do_not_write(self):
        for changes in ({"energy_kcal_100g": "5"}, {"energy_kcal_100g": "NaN"},
                        {"season": "all;winter"}, {"reviewed": "true"}, {"name_en": ""}):
            with self.subTest(changes=changes):
                self.write(self.row, dict(self.row, food_id="other", **changes))
                with self.assertRaises(CommandError):
                    self.run_import(True)
                self.assertEqual(FoodItem.objects.count(), 0)

    def test_duplicate_and_reviewed_record_abort_import(self):
        self.write(self.row, self.row)
        with self.assertRaises(CommandError):
            self.run_import(True)
        self.write(self.row)
        self.run_import(True)
        FoodItem.objects.filter(food_id="sample").update(reviewed=True)
        self.write(dict(self.row, food_id="other"), dict(self.row, name_en="Changed"))
        with self.assertRaises(CommandError):
            self.run_import(True)
        self.assertFalse(FoodItem.objects.filter(food_id="other").exists())
        self.assertEqual(FoodItem.objects.get(food_id="sample").name_en, "Synthetic food")

    def test_recipe_rejects_inverted_age_range(self):
        recipe = Recipe(name_en="Synthetic", steps="Test", min_age_months=12, max_age_months=6)
        with self.assertRaises(ValidationError):
            recipe.full_clean()

    def test_food_admin_requires_staff_and_is_accessible_to_superuser(self):
        url = reverse("admin:foods_fooditem_changelist")
        self.assertEqual(self.client.get(url).status_code, 302)
        admin = get_user_model().objects.create_superuser(username="food-admin", password="test-password")
        self.client.force_login(admin)
        self.assertEqual(self.client.get(url).status_code, 200)
