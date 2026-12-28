"""Simple food suggestions (knowledge-based rules, no machine learning).

For a child it picks foods for each meal slot (staple, protein, vegetable, fruit,
energy boost) using: age limit, diet, season, price, allergies and the child's growth
status. Rule values are in config/food_rules.json and are PROVISIONAL until the
domain expert signs them off. Nutrient numbers are not used yet (see foods.py).
"""
import json
from functools import lru_cache
from math import isfinite
from pathlib import Path

from .foods import DIETS, PRICE_BANDS, SEASONS, load_foods

RULES_PATH = Path(__file__).parent / "config" / "food_rules.json"
DIET_ALLOWS = {"veg": {"veg"}, "egg": {"veg", "egg"}, "nonveg": {"veg", "egg", "nonveg"}}


@lru_cache(maxsize=2)
def load_food_rules(path=RULES_PATH):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def child_from_assessment(result, **extras):
    """Build the child dict from a successful assess_growth() result.
    extras: diet, season, max_price_band, exclude_allergens, exclude_food_ids."""
    ind = result["indicators"]
    child = {"age_months": result["age_months"], "overall": result["overall"],
             "waz_status": ind["waz"]["status"], "haz_status": ind["haz"]["status"],
             "whz_status": ind["whz"]["status"]}
    child.update(extras)
    return child


def _error(field, code, message):
    return {"field": field, "code": code, "message": message}


def _finite_number(value):
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        return False
    try:
        return isfinite(value)
    except OverflowError:
        return False


def _validate(child):
    if not isinstance(child, dict):
        return [_error("child", "INVALID_VALUE", "child must be an object")]
    errors = []
    age = child.get("age_months")
    if age is None:
        errors.append(_error("age_months", "MISSING_FIELD", "age_months is required"))
    elif not _finite_number(age) or age < 0:
        errors.append(_error("age_months", "INVALID_VALUE", "age_months must be a number, 0 or more"))
    diet = child.get("diet", "veg")
    if not isinstance(diet, str) or diet not in DIETS:
        errors.append(_error("diet", "INVALID_VALUE", f"diet must be one of {sorted(DIETS)}"))
    if child.get("season") is not None and (not isinstance(child["season"], str) or child["season"] not in SEASONS):
        errors.append(_error("season", "INVALID_VALUE", f"season must be one of {sorted(SEASONS)}"))
    if child.get("max_price_band") is not None and (not isinstance(child["max_price_band"], str) or child["max_price_band"] not in PRICE_BANDS):
        errors.append(_error("max_price_band", "INVALID_VALUE", f"max_price_band must be one of {list(PRICE_BANDS)}"))
    for field in ("exclude_allergens", "exclude_food_ids"):
        value = child.get(field)
        if value is not None and (not isinstance(value, list) or
                                  any(not isinstance(item, str) or not item.strip() for item in value)):
            errors.append(_error(field, "INVALID_VALUE", f"{field} must be a list of non-empty strings"))
    for field in ("waz_status", "haz_status", "whz_status", "overall"):
        if child.get(field) is not None and not isinstance(child[field], str):
            errors.append(_error(field, "INVALID_VALUE", f"{field} must be a string or null"))
    return errors


def _focus(child):
    """Return (focus list, message codes, refer?) from the growth statuses."""
    waz, haz = child.get("waz_status"), child.get("haz_status")
    whz = child.get("whz_status") or child.get("overall")
    focus, codes = [], []
    if whz == "SAM":
        return focus, ["SAM_FOLLOW_PROTOCOL"], True
    if waz in ("moderately_underweight", "severely_underweight"):
        focus.append("underweight")
    if haz in ("stunted", "severely_stunted"):
        focus.append("stunted")
    if whz == "MAM":
        focus.append("acute")
        codes.append("MAM_SUPPLEMENTARY_ONLY")
    if whz in ("overweight", "obese"):
        focus.append("overweight")
    if "severely_underweight" == waz or "severely_stunted" == haz:
        codes.append("SEVERE_STATUS_REVIEW")
    return focus, codes, False


def _reasons(food, wanted, rules, price_ok_low):
    reasons = [rules["tag_text"][t] for t in sorted(food["tags"] & wanted) if t in rules["tag_text"]]
    if food["price_band"] == "low":
        reasons.append("Low cost")
    if food["seasons"] == {"all"}:
        reasons.append("Available all year")
    return reasons


def suggest_foods(child, foods=None, rules=None, top_n=3, rotate=0, reviewed_only=False):
    """Return meal-slot suggestions for one child. See docs/ml/10_week7_food_notes.md.

    child: age_months (required); optional waz_status, haz_status, whz_status, overall,
           diet (veg/egg/nonveg, default veg), season, max_price_band,
           exclude_allergens (list), exclude_food_ids (list).
    rotate: shift the ranked list so the worker sees different foods on different days.
    reviewed_only: use only foods the domain expert has approved.
    """
    errors = _validate(child)
    if isinstance(top_n, bool) or not isinstance(top_n, int) or not 1 <= top_n <= 100:
        errors.append(_error("top_n", "INVALID_VALUE", "top_n must be an integer between 1 and 100"))
    if isinstance(rotate, bool) or not isinstance(rotate, int) or rotate < 0:
        errors.append(_error("rotate", "INVALID_VALUE", "rotate must be a non-negative integer"))
    if not isinstance(reviewed_only, bool):
        errors.append(_error("reviewed_only", "INVALID_VALUE", "reviewed_only must be a boolean"))
    if errors:
        return {"ok": False, "errors": errors}
    rules = rules or load_food_rules()
    foods = foods if foods is not None else load_foods()
    age = child["age_months"]
    from .guidance import household_portion
    base = {"ok": True, "recommender_version": "0.2", "rules_provisional": bool(rules.get("provisional")),
            "meal_pattern": rules["meal_pattern"], "suggestions": {}, "missing_slots": [],
            "focus": [], "message_codes": [], "all_reviewed": None}

    if age < rules["min_age_months_for_foods"]:
        return dict(base, mode="none", message_codes=["UNDER_6_MONTHS"])
    focus, codes, refer = _focus(child)
    if refer:
        return dict(base, mode="refer", message_codes=codes)

    wanted = set()
    for f in focus:
        wanted |= set(rules["priority_tags"].get(f, []))
    avoid = set(rules["deprioritise_tags_for_overweight"]) if "overweight" in focus else set()
    allowed_diets = DIET_ALLOWS[child.get("diet", "veg")]
    allergens = {item.strip().casefold() for item in child.get("exclude_allergens") or []}
    excluded_ids = {item.strip().casefold() for item in child.get("exclude_food_ids") or []}
    max_band = child.get("max_price_band")
    season = child.get("season")

    def usable(food):
        if food["food_id"].strip().casefold() in excluded_ids or food["min_age_months"] > age:
            return False
        if food["diet"] not in allowed_diets or any(
                label.strip().casefold() in allergens for label in food["allergens"]):
            return False
        if reviewed_only and not food["reviewed"]:
            return False
        if season and food["seasons"] != {"all"} and season not in food["seasons"]:
            return False
        if max_band and PRICE_BANDS.index(food["price_band"]) > PRICE_BANDS.index(max_band):
            return False
        return True

    def score(food):
        s = 3 * len(food["tags"] & wanted) - 3 * len(food["tags"] & avoid)
        s += {"low": 2, "medium": 1, "high": 0}[food["price_band"]]
        s += 1 if food["seasons"] == {"all"} else 0
        return s

    chosen = []
    for slot in rules["meal_pattern"]:
        groups = set(rules["slots"][slot])
        ranked = sorted((f for f in foods if f["group"] in groups and usable(f)),
                        key=lambda f: (-score(f), f["food_id"]))
        if not ranked:
            base["missing_slots"].append(slot)
            continue
        k = rotate % len(ranked)
        ranked = ranked[k:] + ranked[:k]
        picks = ranked[:top_n]
        chosen += picks
        base["suggestions"][slot] = [{
            "food_id": f["food_id"], "name_en": f["name_en"], "name_hi": f["name_hi"],
            "household_portion": household_portion(f),
            "group": f["group"], "reasons": _reasons(f, wanted, rules, True),
            "form_note": f["form_note"] or None, "nutrients": f["nutrients"],
            "nutrient_source": f["nutrient_source"], "reviewed": f["reviewed"],
        } for f in picks]

    base.update(mode="suggest", focus=focus, message_codes=codes,
                all_reviewed=all(f["reviewed"] for f in chosen) if chosen else None)
    return base
