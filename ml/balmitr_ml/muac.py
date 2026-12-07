"""Standalone, provisional WHO MUAC category; not a complete clinical assessment."""
import calendar
import json
import math
from datetime import date
from pathlib import Path

from .age import to_date

RULES_PATH = Path(__file__).parent / "config" / "muac_rules.json"


def load_muac_rules(path=RULES_PATH):
    with open(path, encoding="utf-8") as stream:
        return json.load(stream)


def _add_months(value, months):
    year, zero_month = divmod(value.year * 12 + value.month - 1 + months, 12)
    return date(year, zero_month + 1, min(value.day, calendar.monthrange(year, zero_month + 1)[1]))


def assess_muac(muac_mm, date_of_birth, measurement_date, rules=None, today=None):
    """Return a provisional MUAC-only result or structured input error.

    Age is calendar-based. The result excludes oedema and other indicators and
    must not replace assessment or referral by an appropriately trained person.
    """
    def error(field, code):
        return {"ok": False, "errors": [{"field": field, "code": code}]}

    if isinstance(muac_mm, bool) or not isinstance(muac_mm, (int, float)):
        return error("muac_mm", "INVALID_VALUE")
    try:
        if not math.isfinite(muac_mm) or muac_mm <= 0:
            return error("muac_mm", "INVALID_VALUE")
    except OverflowError:
        return error("muac_mm", "INVALID_VALUE")
    try:
        born = to_date(date_of_birth, "date_of_birth")
        measured = to_date(measurement_date, "measurement_date")
        current = to_date(today, "today") if today is not None else date.today()
    except (TypeError, ValueError, OverflowError):
        return error("date", "INVALID_VALUE")
    if measured < born:
        return error("measurement_date", "BEFORE_BIRTH")
    if measured > current:
        return error("measurement_date", "FUTURE_DATE")
    try:
        cfg = load_muac_rules() if rules is None else rules
        minimum = cfg["min_age_months"]
        maximum = cfg["max_age_months_exclusive"]
        severe = cfg["severe_below_mm"]
        moderate = cfg["moderate_below_mm"]
        if (not isinstance(minimum, int) or isinstance(minimum, bool) or minimum < 0 or
            not isinstance(maximum, int) or isinstance(maximum, bool) or maximum <= minimum or maximum > 1200 or
            not isinstance(severe, (int, float)) or isinstance(severe, bool) or not math.isfinite(severe) or
            not isinstance(moderate, (int, float)) or isinstance(moderate, bool) or not math.isfinite(moderate) or
            not 0 < severe < moderate or not isinstance(cfg["version"], str) or not cfg["version"].strip() or
            not isinstance(cfg["source"], str) or not cfg["source"].strip()):
            return error("rules", "INVALID_CONFIGURATION")
        starts, ends = _add_months(born, minimum), _add_months(born, maximum)
    except (KeyError, TypeError, ValueError, OverflowError, OSError):
        return error("rules", "INVALID_CONFIGURATION")
    if not starts <= measured < ends:
        category = "outside_age_scope"
    elif muac_mm < severe:
        category = "muac_below_severe_threshold"
    elif muac_mm < moderate:
        category = "muac_in_moderate_range"
    else:
        category = "muac_at_or_above_moderate_threshold"
    return {"ok": True, "category": category, "muac_mm": muac_mm, "rules_version": cfg["version"],
            "source": cfg["source"], "review_status": "clinical_review_pending", "scope": "muac_only"}
