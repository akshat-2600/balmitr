"""Compare our weight-for-age z-score with z-scores produced by WHO software.

Fill tests/who_reference_cases.csv with cases you ran in the WHO Anthro software
(columns: sex, date_of_birth, measurement_date, weight_kg, who_waz, source_note).
Never type numbers you did not get from WHO software. The test is skipped while
the file has no cases or the WHO CSV tables are not installed.
"""
import csv
from pathlib import Path

import pytest

from balmitr_ml.growth import assess_growth
from balmitr_ml.reference import DATA_DIR

CASES = Path(__file__).parent / "who_reference_cases.csv"
TABLES_OK = (DATA_DIR / "who2006" / "wfa_boys.csv").exists() and (DATA_DIR / "who2006" / "wfa_girls.csv").exists()


def load_cases():
    with open(CASES, newline="", encoding="utf-8") as f:
        return [r for r in csv.DictReader(f) if r["who_waz"].strip()]


CASE_LIST = load_cases()


@pytest.mark.skipif(not TABLES_OK, reason="WHO CSV tables not installed")
@pytest.mark.skipif(not CASE_LIST, reason="no WHO software cases entered yet")
@pytest.mark.parametrize("case", CASE_LIST)
def test_matches_who_software(case):
    r = assess_growth({
        "sex": case["sex"],
        "date_of_birth": case["date_of_birth"],
        "measurement_date": case["measurement_date"],
        "weight_kg": float(case["weight_kg"]),
    })
    assert r["ok"], r
    assert abs(r["indicators"]["waz"]["z"] - float(case["who_waz"])) <= 0.01
