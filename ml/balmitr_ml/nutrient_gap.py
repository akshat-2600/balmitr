"""Experimental nutrient-gap calculations for synthetic data and offline evaluation.

This module is not connected to the recommendation API. It cannot determine the
clinical suitability of a target, food, preparation, serving, or dietary record.
"""
from math import isfinite

from .foods import NUTRIENT_COLS


def _number(value, name, *, positive=False):
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        raise ValueError(f"{name} must be a finite number")
    try:
        valid = isfinite(value) and (value > 0 if positive else value >= 0)
    except OverflowError:
        valid = False
    if not valid:
        raise ValueError(f"{name} must be finite and {'positive' if positive else 'non-negative'}")
    return value


def _text(value, name):
    if not isinstance(value, str) or not value.strip():
        raise ValueError(f"{name} must be a non-empty string")
    return value.strip()


def _values(values, name, *, positive=False):
    if not isinstance(values, dict) or not values or not set(values).issubset(NUTRIENT_COLS):
        raise ValueError(f"{name} must contain supported nutrient fields")
    return {key: _number(value, f"{name}.{key}", positive=positive) for key, value in values.items()}


def select_age_band(age_months, bands):
    """Find exactly one supplied [minimum, maximum) age band; never interpolate."""
    age = _number(age_months, "age_months")
    if not isinstance(bands, list) or not bands:
        raise ValueError("age bands are required")
    matches = []
    for band in bands:
        if not isinstance(band, dict):
            raise ValueError("invalid age band")
        low = _number(band.get("min_months"), "min_months")
        high = _number(band.get("max_months_exclusive"), "max_months_exclusive", positive=True)
        if high <= low:
            raise ValueError("age band bounds are invalid")
        _text(band.get("source"), "target source")
        _values(band.get("targets"), "targets", positive=True)
        if low <= age < high:
            matches.append(band)
    if len(matches) != 1:
        raise ValueError("age must match exactly one target band")
    return matches[0]


def evaluate_nutrient_gaps(*, age_months, bands, intake, candidates):
    """Rank supplied candidates by capped proportional gap coverage.

    Intake must cover every target, including known zeroes. Candidate values are
    per 100 g; quantities are explicit. Missing nutrients exclude a candidate.
    Caller must independently filter allergies and suitability before using this
    numerical simulation. Result is never a recommendation or clinical advice.
    """
    band = select_age_band(age_months, bands)
    targets = _values(band["targets"], "targets", positive=True)
    consumed = _values(intake, "intake")
    if set(consumed) != set(targets):
        raise ValueError("intake must specify every target nutrient")
    gaps = {key: max(targets[key] - consumed[key], 0) for key in targets}
    if not isinstance(candidates, list):
        raise ValueError("candidates must be a list")
    ranked, excluded, seen = [], [], set()
    for item in candidates:
        if not isinstance(item, dict):
            raise ValueError("candidate must be an object")
        food_id = _text(item.get("food_id"), "food_id")
        if food_id in seen:
            raise ValueError("duplicate food_id")
        seen.add(food_id)
        source = _text(item.get("nutrient_source"), "nutrient_source")
        grams = _number(item.get("portion_g"), "portion_g", positive=True)
        nutrients = item.get("nutrients")
        if nutrients is None or (isinstance(nutrients, dict) and not set(targets).issubset(nutrients)):
            excluded.append(food_id)
            continue
        nutrients = _values(nutrients, "nutrients")
        coverage = {key: min(nutrients[key] * grams / 100, gaps[key]) for key in targets}
        score = sum(coverage[key] / targets[key] for key in targets)
        ranked.append({"food_id": food_id, "portion_g": grams, "nutrient_source": source,
                       "coverage": coverage, "score": score})
    ranked.sort(key=lambda item: (-item["score"], item["food_id"]))
    return {"experimental": True, "target_source": band["source"], "gaps": gaps,
            "ranked": ranked, "excluded_missing_nutrients": excluded}
