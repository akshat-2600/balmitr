"""Boundary for the provisional Week 7 knowledge-based food engine."""


class RecommendationUnavailable(Exception):
    """The inputs or reviewed food and rule data are not ready for use."""


def recommend_from_assessment(*, result, foods, rules, preferences):
    """Call the installed engine only with explicitly supplied reviewed data.

    The database adapter and an allergy-capture contract must be provided before
    this service is connected to an API response.
    """
    if not isinstance(result, dict) or result.get("ok") is not True:
        raise RecommendationUnavailable("A valid assessment is required.")
    if not isinstance(rules, dict) or rules.get("provisional") is not False:
        raise RecommendationUnavailable("Reviewed recommendation rules are required.")
    if not isinstance(foods, list) or not foods or any(
        not isinstance(food, dict) or food.get("reviewed") is not True for food in foods
    ):
        raise RecommendationUnavailable("Reviewed food records are required.")
    allowed = {"diet", "season", "max_price_band", "exclude_allergens", "exclude_food_ids"}
    if (not isinstance(preferences, dict) or set(preferences) - allowed or
            not isinstance(preferences.get("exclude_allergens"), list) or
            any(not isinstance(item, str) or not item.strip() for item in preferences["exclude_allergens"])):
        raise RecommendationUnavailable("Allergy information must be supplied.")
    try:
        from balmitr_ml.food import child_from_assessment, suggest_foods

        child = child_from_assessment(result, **preferences)
        output = suggest_foods(child, foods=foods, rules=rules, reviewed_only=True)
        if not isinstance(output, dict) or output.get("ok") is not True:
            raise RecommendationUnavailable("Recommendation calculation failed.")
        return output
    except (ImportError, KeyError, TypeError, ValueError, OSError) as exc:
        raise RecommendationUnavailable("Recommendation service is unavailable.") from exc
