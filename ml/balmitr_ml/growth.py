"""Growth assessment (version 0.2: weight-for-age only).

Input/output format: docs/ml/04_growth_calculator_spec.md
Weeks 5-6 add height-for-age, weight-for-height, BMI-for-age, status and trend.
"""
from datetime import date
from functools import lru_cache

from ._version import REFERENCE_VERSION, __version__
from .age import age_in_days, age_in_months, to_date
from .config import classify_waz, is_implausible
from .lms import lms_zscore
from .reference import load_table, normalize_sex

MAX_AGE_MONTHS = 72          # Anganwadi children up to 6 years
WHO2006_MAX_DAYS = 1856      # last day covered by WHO 2006 standards (5 years)
REQUIRED = ["sex", "date_of_birth", "measurement_date", "weight_kg"]


@lru_cache(maxsize=32)
def _table(source, indicator, sex, data_dir):
    return load_table(source, indicator, sex, data_dir=data_dir)


def _error(field, code, message):
    return {"field": field, "code": code, "message": message}


def _is_number(x):
    return isinstance(x, (int, float)) and not isinstance(x, bool) and x == x  # x == x filters NaN


def assess_growth(data, data_dir=None, today=None):
    """Return {"ok": True, ...} with results, or {"ok": False, "errors": [...]}.

    data_dir and today are for tests; the backend does not pass them.
    Raises FileNotFoundError if the WHO reference CSV files are not installed.
    """
    errors = []
    for field in REQUIRED:
        if data.get(field) is None:
            errors.append(_error(field, "MISSING_FIELD", f"{field} is required"))
    if errors:
        return {"ok": False, "errors": errors}

    try:
        sex = normalize_sex(data["sex"])
    except ValueError as e:
        errors.append(_error("sex", "INVALID_VALUE", str(e)))
    weight = data["weight_kg"]
    if not _is_number(weight) or weight <= 0:
        errors.append(_error("weight_kg", "INVALID_VALUE", "weight_kg must be a number above 0"))

    born = measured = None
    try:
        born = to_date(data["date_of_birth"], "date_of_birth")
    except ValueError as e:
        errors.append(_error("date_of_birth", "INVALID_VALUE", str(e)))
    try:
        measured = to_date(data["measurement_date"], "measurement_date")
    except ValueError as e:
        errors.append(_error("measurement_date", "INVALID_VALUE", str(e)))

    if born and measured:
        if measured > (today or date.today()):
            errors.append(_error("measurement_date", "FUTURE_DATE", "Measurement date is in the future"))
        elif measured < born:
            errors.append(_error("measurement_date", "BEFORE_BIRTH", "Measurement date is before birth date"))
    if errors:
        return {"ok": False, "errors": errors}

    days = age_in_days(born, measured)
    months = age_in_months(days)
    if months > MAX_AGE_MONTHS:
        return {"ok": False, "errors": [_error("date_of_birth", "AGE_OUT_OF_RANGE",
                                               "Child is older than 72 months")]}

    warnings = []
    waz = {"z": None, "status": None, "reference": "who2006"}
    if days > WHO2006_MAX_DAYS:
        warnings.append({"indicator": "waz", "code": "NEEDS_WHO2007",
                         "message": "Age is above 5 years; WHO 2007 reference is added in Week 5"})
    else:
        lms = _table("who2006", "wfa", sex, str(data_dir) if data_dir else None).get(days)
        if lms is None:
            warnings.append({"indicator": "waz", "code": "OUT_OF_RANGE",
                             "message": "Age not found in WHO weight-for-age table"})
        else:
            z = lms_zscore(weight, *lms, adjust_tails=True)
            z_check = round(z, 6)  # avoid float noise at the cut-offs
            waz["z"] = round(z, 3)
            waz["status"] = classify_waz(z_check)
            if is_implausible("waz", z_check):
                warnings.append({"indicator": "waz", "code": "IMPLAUSIBLE_VALUE",
                                 "message": "Weight looks like a typing mistake; please re-measure"})

    return {
        "ok": True,
        "engine_version": __version__,
        "reference_version": REFERENCE_VERSION,
        "age_days": days,
        "age_months": round(months, 1),
        "indicators": {"waz": waz},
        "warnings": warnings,
        "overall": None,  # added in Week 5-6
    }
