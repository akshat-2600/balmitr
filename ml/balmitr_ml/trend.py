"""Growth trend between visits (deterministic rules, no machine learning).

trend(history) compares the latest visit with the one before it and counts how many
recent visits in a row had no weight gain. Rule values are in config/trend_rules.json
and are PROVISIONAL until the domain expert signs them off.

history: list of dicts, one per visit, in any order:
    measurement_date  "YYYY-MM-DD"            required
    weight_kg         number above 0          required
    length_height_cm  number                  optional (use the adjusted value)
    waz, haz, whz     z-scores                optional
    waz_status, haz_status, whz_status        optional (status labels from assess_growth)
Use history_item_from_assessment() to build an item from an assess_growth result.
"""
import json
import math
from functools import lru_cache
from pathlib import Path

from .age import to_date

RULES_PATH = Path(__file__).parent / "config" / "trend_rules.json"

# Only undernutrition statuses are ranked. Overweight/obese are not "worse" in this sense.
RANKS = {
    "waz": {"normal": 0, "moderately_underweight": 1, "severely_underweight": 2},
    "haz": {"normal": 0, "stunted": 1, "severely_stunted": 2},
    "whz": {"normal": 0, "MAM": 1, "SAM": 2},
}


@lru_cache(maxsize=2)
def load_trend_rules(path=RULES_PATH):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def _is_number(x):
    if not isinstance(x, (int, float)) or isinstance(x, bool):
        return False
    try:
        return math.isfinite(x)
    except OverflowError:
        return False


def history_item_from_assessment(result, measurement_date):
    """Turn a successful assess_growth() result into one history item."""
    m, ind = result["measurement"], result["indicators"]
    return {
        "measurement_date": to_date(measurement_date, "measurement_date").isoformat(),
        "weight_kg": m["weight_kg"],
        "length_height_cm": m["length_height_cm_used"],
        "waz": ind["waz"]["z"], "haz": ind["haz"]["z"], "whz": ind["whz"]["z"],
        "waz_status": ind["waz"]["status"], "haz_status": ind["haz"]["status"],
        "whz_status": ind["whz"]["status"],
    }


def _clean(history):
    errors, items = [], []
    for i, h in enumerate(history):
        try:
            d = to_date(h.get("measurement_date"), "measurement_date")
        except (ValueError, AttributeError):
            errors.append({"index": i, "field": "measurement_date", "code": "INVALID_VALUE",
                           "message": "measurement_date must be a date or YYYY-MM-DD"})
            continue
        if not _is_number(h.get("weight_kg")) or h["weight_kg"] <= 0:
            errors.append({"index": i, "field": "weight_kg", "code": "INVALID_VALUE",
                           "message": "weight_kg must be a number above 0"})
            continue
        invalid_optional = False
        for field in ("length_height_cm", "waz", "haz", "whz"):
            value = h.get(field)
            if value is not None and (not _is_number(value) or (field == "length_height_cm" and value <= 0)):
                errors.append({"index": i, "field": field, "code": "INVALID_VALUE", "message": "Invalid numeric value"})
                invalid_optional = True
        if invalid_optional:
            continue
        items.append((d, h))
    dates = [d for d, _ in items]
    if len(set(dates)) != len(dates):
        errors.append({"index": None, "field": "measurement_date", "code": "DUPLICATE_DATE",
                       "message": "Two visits have the same date"})
    return errors, sorted(items, key=lambda t: t[0])


def _status_change(indicator, old, new):
    ranks = RANKS[indicator]
    if old not in ranks or new not in ranks:
        return "not_compared"
    if ranks[new] > ranks[old]:
        return "worsened"
    if ranks[new] < ranks[old]:
        return "improved"
    return "same"


def _diff(new, old, digits):
    if _is_number(new) and _is_number(old):
        return round(new - old, digits)
    return None


def trend(history, rules=None):
    """Compare the latest visit with the previous one. Returns a dict (see module docs)."""
    rules = rules or load_trend_rules()
    errors, items = _clean(history)
    if errors:
        return {"ok": False, "errors": errors}
    if len(items) < 2:
        return {"ok": True, "visits_used": len(items), "flags": [],
                "note": "At least 2 visits are needed to see a trend"}

    (d_old, old), (d_new, new) = items[-2], items[-1]
    days = (d_new - d_old).days
    weight_change = round(new["weight_kg"] - old["weight_kg"], 3)
    h_old = old.get("length_height_cm")
    h_new = new.get("length_height_cm")
    height_change = _diff(h_new, h_old, 1)
    z_change = {k: _diff(new.get(k), old.get(k), 3) for k in ("waz", "haz", "whz")}
    status_change = {k: _status_change(k, old.get(f"{k}_status"), new.get(f"{k}_status"))
                     for k in ("waz", "haz", "whz")}

    # number of latest visit-intervals in a row with no weight gain
    min_days = rules["min_days_between_visits"]
    consecutive = 0
    for i in range(len(items) - 1, 0, -1):
        gap = (items[i][0] - items[i - 1][0]).days
        change = items[i][1]["weight_kg"] - items[i - 1][1]["weight_kg"]
        if gap >= min_days and change <= 0:
            consecutive += 1
        else:
            break

    flags = []
    if days < min_days:
        flags.append({"code": "INTERVAL_TOO_SHORT", "indicator": None,
                      "message": f"Visits are less than {min_days} days apart; trend not judged"})
    else:
        if weight_change < 0:
            flags.append({"code": "WEIGHT_LOSS", "indicator": "weight",
                          "message": "Weight is lower than at the previous visit"})
        elif weight_change == 0:
            flags.append({"code": "WEIGHT_UNCHANGED", "indicator": "weight",
                          "message": "Weight has not increased since the previous visit"})
        if height_change is not None and height_change < -rules["height_decrease_tolerance_cm"]:
            flags.append({"code": "HEIGHT_LOWER_THAN_BEFORE", "indicator": "height",
                          "message": "Height/length is lower than at the previous visit; please re-measure"})
        for k in ("waz", "haz", "whz"):
            if status_change[k] == "worsened":
                flags.append({"code": f"{k.upper()}_WORSENED", "indicator": k,
                              "message": f"{k.upper()} status is worse than at the previous visit"})
        if consecutive >= rules["faltering_consecutive_visits"]:
            flags.append({"code": "GROWTH_FALTERING_SUSPECTED", "indicator": "weight",
                          "message": f"No weight gain at the last {consecutive} visits in a row"})

    return {
        "ok": True,
        "visits_used": len(items),
        "previous": {"date": d_old.isoformat(), "weight_kg": old["weight_kg"]},
        "latest": {"date": d_new.isoformat(), "weight_kg": new["weight_kg"]},
        "days_between": days,
        "weight_change_kg": weight_change,
        "height_change_cm": height_change,
        "z_change": z_change,
        "status_change": status_change,
        "consecutive_weight_not_increased": consecutive,
        "flags": flags,
        "rules_provisional": bool(rules.get("provisional")),
    }
