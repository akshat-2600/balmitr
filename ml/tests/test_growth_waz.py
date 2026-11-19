"""Tests for assess_growth (weight-for-age only).

IMPORTANT: these use a FAKE WHO table (L=1, M=10, S=0.1 for every day) written
inside the test. They test the logic and the error handling, not WHO accuracy.
With L=1, M=10, S=0.1: weight 8 kg gives z = -2, and 7 kg gives z = -3.
"""
from datetime import date

import pytest

from balmitr_ml.growth import assess_growth

TODAY = date(2026, 11, 17)


@pytest.fixture
def fake_dir(tmp_path):
    for sex in ("boys", "girls"):
        folder = tmp_path / "who2006"
        folder.mkdir(exist_ok=True)
        rows = "key,L,M,S\n" + "\n".join(f"{d},1.0,10.0,0.1" for d in range(0, 1857))
        (folder / f"wfa_{sex}.csv").write_text(rows, encoding="utf-8")
    return tmp_path


def run(fake_dir, **override):
    data = {"sex": "F", "date_of_birth": "2025-01-01", "measurement_date": "2026-01-01", "weight_kg": 9.0}
    data.update(override)
    return assess_growth(data, data_dir=fake_dir, today=TODAY)


def test_normal_child(fake_dir):
    r = run(fake_dir, weight_kg=9.0)
    assert r["ok"] is True
    assert r["age_days"] == 365
    assert r["indicators"]["waz"]["z"] == pytest.approx(-1.0, abs=1e-3)
    assert r["indicators"]["waz"]["status"] == "normal"
    assert r["warnings"] == []
    assert r["engine_version"] and r["reference_version"]


@pytest.mark.parametrize("weight,status", [
    (8.01, "normal"),
    (7.99, "moderately_underweight"),
    (7.01, "moderately_underweight"),
    (6.99, "severely_underweight"),
])
def test_status_boundaries(fake_dir, weight, status):
    assert run(fake_dir, weight_kg=weight)["indicators"]["waz"]["status"] == status


def test_exact_cutoffs_use_rounding_guard(fake_dir):
    assert run(fake_dir, weight_kg=8.0)["indicators"]["waz"]["status"] == "normal"
    assert run(fake_dir, weight_kg=7.0)["indicators"]["waz"]["status"] == "moderately_underweight"


def test_implausible_weight_gets_warning(fake_dir):
    r = run(fake_dir, weight_kg=2.0)      # z = -8
    assert r["ok"] is True
    assert any(w["code"] == "IMPLAUSIBLE_VALUE" for w in r["warnings"])


def test_sex_text_variants(fake_dir):
    assert run(fake_dir, sex="male")["ok"] and run(fake_dir, sex="Girl")["ok"]


def test_above_five_years_needs_who2007(fake_dir):
    r = run(fake_dir, date_of_birth="2020-06-01", measurement_date="2026-06-01")  # about 6 years
    assert r["ok"] is True
    assert r["indicators"]["waz"]["z"] is None
    assert any(w["code"] == "NEEDS_WHO2007" for w in r["warnings"])


def codes(result):
    return {e["code"] for e in result["errors"]}


def test_missing_fields(fake_dir):
    r = assess_growth({"sex": "M"}, data_dir=fake_dir, today=TODAY)
    assert r["ok"] is False and codes(r) == {"MISSING_FIELD"}
    assert {e["field"] for e in r["errors"]} == {"date_of_birth", "measurement_date", "weight_kg"}


def test_before_birth(fake_dir):
    assert codes(run(fake_dir, measurement_date="2024-12-31")) == {"BEFORE_BIRTH"}


def test_future_date(fake_dir):
    assert codes(run(fake_dir, measurement_date="2027-01-01")) == {"FUTURE_DATE"}


@pytest.mark.parametrize("w", [0, -3, "9", None, True, float("nan")])
def test_bad_weight(fake_dir, w):
    r = run(fake_dir, weight_kg=w)
    assert r["ok"] is False
    assert codes(r) <= {"INVALID_VALUE", "MISSING_FIELD"}


def test_bad_sex_and_date(fake_dir):
    r = run(fake_dir, sex="x", date_of_birth="10-03-2024")
    assert codes(r) == {"INVALID_VALUE"} and len(r["errors"]) == 2


def test_older_than_72_months(fake_dir):
    assert codes(run(fake_dir, date_of_birth="2019-01-01", measurement_date="2026-06-01")) == {"AGE_OUT_OF_RANGE"}


def test_never_crashes_on_odd_input(fake_dir):
    r = run(fake_dir, weight_kg=10 ** 9)
    assert r["ok"] is True
