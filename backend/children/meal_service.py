"""Adapt reviewed records to the installed engine. Never persist allergy inputs."""
import json
import uuid
from pathlib import Path

from django.conf import settings
from django.core.cache import cache
from django.core.exceptions import ValidationError
from django.utils import timezone
from django.utils.crypto import salted_hmac

from foods.models import GROUPS, FoodItem, HouseholdPortion, Recipe
from .models import RecommendationFeedback
from .recommendation_service import RecommendationUnavailable, recommend_from_assessment


def require(condition):
    if not condition:
        raise RecommendationUnavailable()


def fingerprint(data):
    return salted_hmac("week7.meal", json.dumps(data, sort_keys=True, default=str, allow_nan=False),
                       algorithm="sha256").hexdigest()


def checked(instance):
    instance.full_clean(validate_unique=False, validate_constraints=False)
    return instance


def load_context(child, actor):
    try:
        return _context(child, actor)
    except (ValidationError, OSError, ValueError, KeyError, TypeError, AttributeError, OverflowError) as exc:
        raise RecommendationUnavailable() from exc


def reviewed_rules():
    require(settings.RECOMMENDATION_RULES_PATH)
    rules = json.loads(Path(settings.RECOMMENDATION_RULES_PATH).read_text(encoding="utf-8-sig"))
    require(isinstance(rules, dict))
    require(rules["provisional"] is False)
    for field, limit in (("version", 64), ("source", 500)):
        require(isinstance(rules[field], str) and rules[field].strip() and len(rules[field]) <= limit)
    require(type(rules["max_measurement_age_days"]) is int and rules["max_measurement_age_days"] >= 0)
    require(type(rules["min_age_months_for_foods"]) is int and rules["min_age_months_for_foods"] >= 0)
    require(isinstance(rules["meal_pattern"], list) and 0 < len(rules["meal_pattern"]) <= 20)
    for slot in rules["meal_pattern"]:
        require(isinstance(slot, str) and slot.strip() and len(slot) <= 80 and
                isinstance(rules["slots"][slot], list) and rules["slots"][slot])
        require(all(group in GROUPS for group in rules["slots"][slot]))
    require(len(set(rules["meal_pattern"])) == len(rules["meal_pattern"]))
    require(isinstance(rules["tag_text"], dict) and all(
        isinstance(text, str) and text.strip() and len(text) <= 500 for text in rules["tag_text"].values()))
    return rules


def reviewed_foods():
    foods = []
    for row in FoodItem.objects.filter(reviewed=True).order_by("food_id")[:1001]:
        checked(row)
        food = {k: getattr(row, k) for k in ("food_id", "name_en", "name_hi", "group", "diet",
                "min_age_months", "price_band", "form_note", "reviewed", "tags", "allergens", "seasons")}
        require(len(row.form_note) <= 10000)
        food.update(nutrients={}, nutrient_source=row.nutrient_source)
        foods.append(food)
    require(0 < len(foods) <= 1000)
    allergens = sorted({x for food in foods for x in food["allergens"]})
    require(len(allergens) <= 100 and all(x == x.strip().casefold() and len(x) <= 80 for x in allergens))
    return foods, allergens


def _context(child, actor):
    require(child.consent_status == "recorded" and child.consent_recorded_at and child.deleted_at is None)
    rules = reviewed_rules()
    measurement = child.measurements.filter(deleted_at__isnull=True).order_by(
        "-measurement_date", "-created_at", "id").first()
    require(measurement and not measurement.oedema)
    today = timezone.localdate()
    require(0 <= (today - measurement.measurement_date).days <= rules["max_measurement_age_days"])
    assessment = measurement.assessments.filter(
        measurement_version=measurement.version, measurement_date=measurement.measurement_date,
        child_date_of_birth=child.date_of_birth, child_sex=child.sex).first()
    require(assessment)
    result = assessment.result
    require(result["ok"] is True and result["warnings"] == [] and result["overall"] == "normal")
    require(all(result["indicators"][key]["status"] == "normal" for key in ("waz", "haz", "whz")))
    require(result["age_days"] == (measurement.measurement_date - child.date_of_birth).days)
    # Use completed calendar months for eligibility, not rounded decimal age.
    date = measurement.measurement_date
    birth = child.date_of_birth
    months = (date.year - birth.year) * 12 + date.month - birth.month - int(date.day < birth.day)
    require(months >= rules["min_age_months_for_foods"])
    foods, allergens = reviewed_foods()
    portions = {}
    for portion in HouseholdPortion.objects.filter(
            reviewed=True, min_months__lte=months, max_months__gte=months).select_related("food"):
        if portion.reviewer.strip() and portion.source.startswith("https://"):
            portions.setdefault(portion.food.food_id, []).append(checked(portion))
    for row in foods:
        matches = portions.get(row["food_id"], [])
        if len(matches) == 1:
            row.update(portion_en=matches[0].portion_en, portion_hi=matches[0].portion_hi)
    recipes = []
    for recipe in Recipe.objects.filter(reviewed=True).order_by("pk").prefetch_related(
            "ingredient_rows__food")[:501]:
        if recipe.draft_key and not (recipe.reviewer.strip() and recipe.source.startswith("https://")):
            continue
        checked(recipe)
        require(len(recipes) < 500 and recipe.steps.strip() and len(recipe.steps) <= 10000)
        if months < recipe.min_age_months or (recipe.max_age_months is not None and months > recipe.max_age_months):
            continue
        ingredients = []
        for item in sorted(recipe.ingredient_rows.all(), key=lambda row: row.pk):
            checked(item)
            ingredients.append({"food_id": item.food.food_id, "name": item.food.name_en, "name_hi": item.food.name_hi,
                                "quantity": str(item.quantity) if item.quantity is not None else "", "unit": item.unit})
        if ingredients and len(ingredients) <= 50:
            recipes.append({"name": recipe.name_en, "name_hi": recipe.name_hi, "steps_hi": recipe.steps_hi,
                            "steps": recipe.steps, "ingredients": ingredients})
    version = fingerprint([actor.pk, child.pk, child.centre_id, child.version, child.consent_recorded_at,
                           today, assessment.pk, result, rules, foods, recipes])
    return MealContext(version, rules, dict(result, age_months=months), foods, recipes, allergens, date)


class MealContext:
    def __init__(self, version, rules, result, foods, recipes, allergens, date):
        self.version = version
        self.rules = rules
        self.result = result
        self.foods = foods
        self.recipes = recipes
        self.options = {"context": version, "allergens": allergens, "source": rules["source"],
                        "rules_version": rules["version"], "measurement_date": date.isoformat()}

    def generate(self, diet, exclusions):
        key = "meal:" + fingerprint([self.version, diet, sorted(exclusions)])
        response = cache.get(key)
        if response is not None and cache.get("meal-receipt:" + response["receipt"]) == self.version:
            return response
        foods = [dict(row, **{k: set(row[k]) for k in ("allergens", "tags", "seasons")}) for row in self.foods]
        output = recommend_from_assessment(result=self.result, foods=foods, rules=self.rules,
                                           preferences={"diet": diet, "exclude_allergens": exclusions})
        require(output.get("mode") == "suggest" and output.get("all_reviewed") is True and
                output.get("rules_provisional") is False and not output.get("message_codes"))
        picks = []
        for slot, rows in output["suggestions"].items():
            for row in rows:
                picks.append({"slot": slot, "name": row["name_en"], "note": row["form_note"] or "",
                              "name_hi": row.get("name_hi", ""), "household_portion": row.get("household_portion"),
                              "reasons": row["reasons"], "food_id": row["food_id"]})
        if not picks:
            raise RecommendationUnavailable()
        ids = {pick["food_id"] for pick in picks}
        recipes = [r for r in self.recipes if all(i["food_id"] in ids for i in r["ingredients"])]
        receipt = str(uuid.uuid4())
        response = {**self.options, "picks": picks, "recipes": recipes[:3], "receipt": receipt,
                    "recommender_version": output.get("recommender_version"),
                    "missing_slots": output["missing_slots"]}
        cache.set("meal-receipt:" + receipt, self.version, timeout=900)
        cache.set(key, response, timeout=120)
        return response

    def rate(self, receipt, helpful):
        if cache.get("meal-receipt:" + str(receipt)) != self.version:
            return False
        RecommendationFeedback.objects.update_or_create(
            receipt=receipt, defaults={"helpful": helpful, "rules_version": self.rules["version"]})
        return True
