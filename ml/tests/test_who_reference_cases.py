"""Week 4 cases (weight-for-age only) from tests/who_reference_cases.csv.

Columns: sex, date_of_birth, measurement_date, weight_kg, who_waz, source_note.
Weight-for-age does not depend on height, so a neutral height is supplied only to
satisfy the input rules. Skipped when the file has no cases or tables are missing.
"""
import csv
from pathlib import Path

import pytest

from balmitr_ml.age import age_in_days
from balmitr_ml.growth import assess_growth
from balmitr_ml.reference import DATA_DIR

CASES = Path(__file__).parent / "who_reference_cases.csv"
NEEDED = [DATA_DIR / "who2006" / f"{i}_{s}.csv" for i in ("wfa", "lhfa", "bfa", "wfl", "wfh") for s in ("boys", "girls")]
TABLES_OK = all(p.exists() for p in NEEDED)


def load_cases():
    with open(CASES, newline="", encoding="utf-8") as f:
        return [r for r in csv.DictReader(f) if r["who_waz"].strip()]


CASE_LIST = load_cases()


@pytest.mark.skipif(not TABLES_OK, reason="WHO CSV tables not installed")
@pytest.mark.skipif(not CASE_LIST, reason="no WHO software cases entered yet")
@pytest.mark.parametrize("case", CASE_LIST)
def test_waz_matches_who_software(case):
    days = age_in_days(case["date_of_birth"], case["measurement_date"])
    r = assess_growth({
        "sex": case["sex"], "date_of_birth": case["date_of_birth"],
        "measurement_date": case["measurement_date"], "weight_kg": float(case["weight_kg"]),
        "length_height_cm": 80.0, "position": "lying" if days < 731 else "standing", "oedema": False,
    })
    assert r["ok"], r
    assert abs(r["indicators"]["waz"]["z"] - float(case["who_waz"])) <= 0.01
