from django.conf import settings
from django.core.exceptions import ValidationError
from django.core.management.base import BaseCommand, CommandError

from children.meal_service import reviewed_foods, reviewed_rules
from children.recommendation_service import RecommendationUnavailable
from foods.models import FoodItem, Recipe


class Command(BaseCommand):
    help = "Check meal configuration and catalogue without reading child records or changing data."

    def add_arguments(self, parser):
        parser.add_argument("--rules-only", action="store_true")

    def handle(self, *args, **options):
        if not settings.RECOMMENDATION_RULES_PATH:
            raise CommandError("RECOMMENDATION_RULES_PATH is unset.")
        try:
            rules = reviewed_rules()
        except (RecommendationUnavailable, KeyError, ValueError, TypeError, OSError) as exc:
            raise CommandError("Cannot load reviewed rules. Check the file, review metadata and meal slots.") from exc
        self.stdout.write(f"Validated rules version {rules['version']}.")
        if options["rules_only"]:
            return
        if not FoodItem.objects.filter(reviewed=True).exists():
            raise CommandError("No reviewed foods. Rule review does not approve individual records.")
        try:
            foods, allergens = reviewed_foods()
        except (RecommendationUnavailable, ValidationError) as exc:
            raise CommandError("Invalid reviewed food catalogue or allergen labels.") from exc
        self.stdout.write(f"Reviewed foods: {len(foods)}. Allergen labels: {len(allergens)}. "
                          f"Reviewed recipes: {Recipe.objects.filter(reviewed=True).count()}.")
        groups = {food["group"] for food in foods}
        for slot in rules["meal_pattern"]:
            if groups.isdisjoint(rules["slots"][slot]):
                self.stdout.write(self.style.WARNING(f"No reviewed foods for slot {slot}."))
