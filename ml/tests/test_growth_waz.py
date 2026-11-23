"""Weight-for-age through assess_growth. Uses FAKE tables from conftest.py (not WHO values).
With the fake table, weight 8 kg gives z = -2 and 7 kg gives z = -3."""
import pytest


def test_normal_child(run):
    r = run(weight_kg=9.0)
    assert r["ok"] is True
    assert r["age_days"] == 365
    assert r["indicators"]["waz"]["z"] == pytest.approx(-1.0, abs=1e-3)
    assert r["indicators"]["waz"]["status"] == "normal"
    assert r["engine_version"] and r["reference_version"]


@pytest.mark.parametrize("weight,status", [
    (8.01, "normal"), (7.99, "moderately_underweight"),
    (7.01, "moderately_underweight"), (6.99, "severely_underweight"),
])
def test_status_boundaries(run, weight, status):
    assert run(weight_kg=weight)["indicators"]["waz"]["status"] == status


def test_exact_cutoffs_use_rounding_guard(run):
    assert run(weight_kg=8.0)["indicators"]["waz"]["status"] == "normal"
    assert run(weight_kg=7.0)["indicators"]["waz"]["status"] == "moderately_underweight"


def test_implausible_weight_gets_warning(run):
    r = run(weight_kg=2.0)  # z = -8
    assert r["ok"] is True
    assert any(w["code"] == "IMPLAUSIBLE_VALUE" and w["indicator"] == "waz" for w in r["warnings"])


def test_sex_text_variants(run):
    assert run(sex="male")["ok"] and run(sex="Girl")["ok"]


def test_huge_weight_does_not_crash(run):
    assert run(weight_kg=10 ** 9)["ok"] is True
