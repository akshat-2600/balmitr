"""Compare our z-scores with z-scores from the WHO Anthro software (all indicators).

Fill tests/who_cases_all_indicators.csv with children you entered in the WHO software.
Leave a who_* cell empty if you did not get that value. Never type numbers you did not
get from WHO. Skipped while the file is empty or the WHO CSV tables are not installed.
"""
import csv
from pathlib import Path

import pytest

from balmitr_ml.growth import assess_growth
from balmitr_ml.reference import DATA_DIR, VALID_INDICATORS

CASES = Path(__file__).parent / "who_cases_all_indicators.csv"
NEEDED = ([DATA_DIR / "who2006" / f"{i}_{s}.csv" for i in sorted(VALID_INDICATORS["who2006"]) for s in ("boys", "girls")]
          + [DATA_DIR / "who2007" / f"{i}_{s}.csv" for i in sorted(VALID_INDICATORS["who2007"]) for s in ("boys", "girls")])
TABLES_OK = all(p.exists() for p in NEEDED)


def load_cases():
    with open(CASES, newline="", encoding="utf-8") as f:
        return [r for r in csv.DictReader(f)
                if any(r[k].strip() for k in ("who_waz", "who_haz", "who_whz", "who_baz"))]


CASE_LIST = load_cases()


@pytest.mark.skipif(not TABLES_OK, reason="not all 16 WHO CSV tables are installed")
@pytest.mark.skipif(not CASE_LIST, reason="no WHO software cases entered yet")
@pytest.mark.parametrize("case", CASE_LIST)
def test_matches_who_software(case):
    r = assess_growth({
        "sex": case["sex"], "date_of_birth": case["date_of_birth"],
        "measurement_date": case["measurement_date"], "weight_kg": float(case["weight_kg"]),
        "length_height_cm": float(case["length_height_cm"]), "position": case["position"],
        "oedema": case["oedema"].strip().lower() == "true",
    })
    assert r["ok"], r
    for key in ("waz", "haz", "whz", "baz"):
        if case[f"who_{key}"].strip():
            assert abs(r["indicators"][key]["z"] - float(case[f"who_{key}"])) <= 0.01, key
