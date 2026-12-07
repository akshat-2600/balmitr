"""Growth assessment (version 0.3: weight-for-age, length/height-for-age,
weight-for-length/height and BMI-for-age).

Input/output format: docs/ml/04_growth_calculator_spec.md and docs/ml/07_week5_notes.md
Week 6 adds trend rules (history of visits).
"""
from datetime import date
from functools import lru_cache
from math import isfinite

from ._version import REFERENCE_VERSION, __version__
from .age import DAYS_PER_MONTH, age_in_days, age_in_months, to_date
from .config import (classify_baz, classify_haz, classify_waz, classify_whz,
                     is_implausible, measurement_config)
from .lms import lms_zscore
from .reference import load_table, normalize_sex

REQUIRED = ["sex", "date_of_birth", "measurement_date", "weight_kg",
            "length_height_cm", "position", "oedema"]


@lru_cache(maxsize=64)
def _table(source, indicator, sex, data_dir):
    return load_table(source, indicator, sex, data_dir=data_dir)


def _error(field, code, message):
    return {"field": field, "code": code, "message": message}


def _warn(indicator, code, message):
    return {"indicator": indicator, "code": code, "message": message}


def _is_number(x):
    if not isinstance(x, (int, float)) or isinstance(x, bool):
        return False
    try:
        return isfinite(x)
    except OverflowError:
        return False


def adjust_length_height(value_cm, position, age_days, cfg=None):
    """WHO rule: under 24 months length is measured lying, from 24 months height standing.

    A child under 24 months measured standing: add the adjustment.
    A child 24 months or older measured lying: subtract the adjustment.
    Returns (value_used, adjustment_applied).
    """
    cfg = cfg or measurement_config()
    adj = cfg["length_height_adjustment_cm"]
    if age_days < cfg["lying_standing_switch_days"] and position == "standing":
        return value_cm + adj, adj
    if age_days >= cfg["lying_standing_switch_days"] and position == "lying":
        return value_cm - adj, -adj
    return value_cm, 0.0


def _validate(data, today):
    """Return (errors, parsed) where parsed holds clean values."""
    errors, p = [], {}
    for field in REQUIRED:
        if data.get(field) is None:
            errors.append(_error(field, "MISSING_FIELD", f"{field} is required"))
    if errors:
        return errors, p

    try:
        p["sex"] = normalize_sex(data["sex"])
    except ValueError as e:
        errors.append(_error("sex", "INVALID_VALUE", str(e)))

    for field in ("weight_kg", "length_height_cm"):
        if not _is_number(data[field]) or data[field] <= 0:
            errors.append(_error(field, "INVALID_VALUE", f"{field} must be a number above 0"))
        else:
            p[field] = float(data[field])

    pos = str(data["position"]).strip().lower()
    if pos not in ("lying", "standing"):
        errors.append(_error("position", "INVALID_VALUE", "position must be 'lying' or 'standing'"))
    else:
        p["position"] = pos

    if not isinstance(data["oedema"], bool):
        errors.append(_error("oedema", "INVALID_VALUE", "oedema must be true or false"))
    else:
        p["oedema"] = data["oedema"]

    muac = data.get("muac_mm")
    if muac is not None:
        if not _is_number(muac) or muac <= 0:
            errors.append(_error("muac_mm", "INVALID_VALUE", "muac_mm must be a number above 0"))
        else:
            p["muac_mm"] = float(muac)

    for field in ("date_of_birth", "measurement_date"):
        try:
            p[field] = to_date(data[field], field)
        except ValueError as e:
            errors.append(_error(field, "INVALID_VALUE", str(e)))
    if "date_of_birth" in p and "measurement_date" in p:
        if p["measurement_date"] > (today or date.today()):
            errors.append(_error("measurement_date", "FUTURE_DATE", "Measurement date is in the future"))
        elif p["measurement_date"] < p["date_of_birth"]:
            errors.append(_error("measurement_date", "BEFORE_BIRTH", "Measurement date is before birth date"))
    return errors, p


def assess_growth(data, data_dir=None, today=None):
    """Return {"ok": True, ...} with results, or {"ok": False, "errors": [...]}.

    data_dir and today are for tests; the backend does not pass them.
    Raises FileNotFoundError if the WHO reference CSV files are not installed.
    """
    errors, p = _validate(data, today)
    if errors:
        return {"ok": False, "errors": errors}

    cfg = measurement_config()
    dd = str(data_dir) if data_dir else None
    days = age_in_days(p["date_of_birth"], p["measurement_date"])
    months = age_in_months(days)
    if months > cfg["max_age_months"]:
        return {"ok": False, "errors": [_error("date_of_birth", "AGE_OUT_OF_RANGE",
                                               "Child is older than 72 months")]}

    height, adj = adjust_length_height(p["length_height_cm"], p["position"], days, cfg)
    if height <= 0:
        return {"ok": False, "errors": [_error("length_height_cm", "INVALID_VALUE",
                                               "length_height_cm is not valid after adjustment")]}

    under5 = days <= cfg["who2006_max_days"]
    src = "who2006" if under5 else "who2007"
    age_key = days if under5 else int(days / DAYS_PER_MONTH)   # days (2006) or completed months (2007)
    sex, weight, oedema = p["sex"], p["weight_kg"], p["oedema"]
    try:
        bmi = weight / (height / 100) ** 2
    except (OverflowError, ZeroDivisionError):
        return {"ok": False, "errors": [_error("length_height_cm", "INVALID_VALUE",
                                               "BMI cannot be calculated from these measurements")]}
    if not isfinite(bmi):
        return {"ok": False, "errors": [_error("length_height_cm", "INVALID_VALUE",
                                               "BMI cannot be calculated from these measurements")]}
    warnings = []

    if adj:
        warnings.append(_warn("length_height", "LENGTH_HEIGHT_ADJUSTED",
                              f"Measured {p['position']}; {adj:+.1f} cm applied as WHO requires for this age"))
    if oedema:
        warnings.append(_warn("whz", "OEDEMA_PRESENT",
                              "Swelling of both feet is a danger sign; refer as per protocol"))

    def compute(name, table_name, key, value, adjust_tails, source=src):
        lms = _table(source, table_name, sex, dd).get(key)
        if lms is None:
            warnings.append(_warn(name, "OUT_OF_RANGE", f"{name.upper()} value or age is outside the WHO table"))
            return None, None
        z = lms_zscore(value, *lms, adjust_tails=adjust_tails)
        z_check = round(z, 6)                       # avoid float noise at the cut-offs
        if is_implausible(name, z_check):
            warnings.append(_warn(name, "IMPLAUSIBLE_VALUE",
                                  f"{name.upper()} looks like a typing mistake; please re-measure"))
        return round(z, 3), z_check

    waz, waz_c = compute("waz", "wfa", age_key, weight, True)
    haz, haz_c = compute("haz", "lhfa" if under5 else "hfa", age_key, height, False)
    baz, baz_c = compute("baz", "bfa", age_key, bmi, True)

    whz = whz_c = None
    whz_table = None
    if under5:
        whz_table = "wfl" if days < cfg["lying_standing_switch_days"] else "wfh"
        whz, whz_c = compute("whz", whz_table, height, weight, True)
    else:
        warnings.append(_warn("whz", "WHZ_NOT_AVAILABLE",
                              "Weight-for-height is not available above 5 years (no WHO table)"))

    whz_status = classify_whz(whz_c, oedema and under5)

    return {
        "ok": True,
        "engine_version": __version__,
        "reference_version": REFERENCE_VERSION,
        "age_days": days,
        "age_months": round(months, 1),
        "measurement": {
            "weight_kg": weight,
            "length_height_cm_entered": p["length_height_cm"],
            "length_height_cm_used": round(height, 1),
            "position": p["position"],
            "adjustment_cm": adj,
            "bmi": round(bmi, 2),
            "oedema": oedema,
            "muac_mm": p.get("muac_mm"),
        },
        "indicators": {
            "waz": {"z": waz, "status": None if waz_c is None else classify_waz(waz_c), "reference": src},
            "haz": {"z": haz, "status": None if haz_c is None else classify_haz(haz_c), "reference": src},
            "whz": {"z": whz, "status": whz_status, "reference": src if under5 else None, "table": whz_table},
            "baz": {"z": baz, "status": None if baz_c is None else classify_baz(baz_c), "reference": src},
        },
        "warnings": warnings,
        "overall": whz_status,    # most serious acute status; None if it cannot be found
    }
