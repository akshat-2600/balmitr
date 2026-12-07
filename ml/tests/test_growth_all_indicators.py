"""All four indicators, tables, adjustments, oedema, older children and errors.
Uses FAKE tables from conftest.py (not WHO values)."""
import pytest

from balmitr_ml.growth import adjust_length_height, assess_growth


def codes(r):
    return {e["code"] for e in r["errors"]}


def warn_codes(r, indicator=None):
    return {w["code"] for w in r["warnings"] if indicator in (None, w["indicator"])}


# ---------- normal child, all indicators ----------
def test_all_indicators_for_normal_child(run):
    r = run(weight_kg=9.0, length_height_cm=80.0)
    ind = r["indicators"]
    assert ind["waz"]["z"] == pytest.approx(-1.0, abs=1e-3)
    assert ind["haz"]["z"] == pytest.approx(0.0, abs=1e-3)
    assert ind["whz"]["z"] == pytest.approx(-1.0, abs=1e-3)
    assert ind["whz"]["table"] == "wfl"
    bmi = 9.0 / 0.8 ** 2
    assert r["measurement"]["bmi"] == pytest.approx(round(bmi, 2))
    assert ind["baz"]["z"] == pytest.approx((bmi / 16 - 1) / 0.1, abs=1e-3)
    assert ind["baz"]["status"] == "info"
    assert r["overall"] == "normal"
    assert r["warnings"] == []
    assert all(ind[k]["reference"] == "who2006" for k in ("waz", "haz", "whz", "baz"))


# ---------- height-for-age ----------
@pytest.mark.parametrize("height,status", [
    (76.5, "normal"),             # z = -0.7
    (71.9, "stunted"),            # z = -2.05
    (67.9, "severely_stunted"),   # z = -3.025
])
def test_haz_status(run, height, status):
    assert run(length_height_cm=height)["indicators"]["haz"]["status"] == status


# ---------- weight-for-length/height status ----------
@pytest.mark.parametrize("weight,status", [
    (7.9, "MAM"), (6.9, "SAM"), (9.0, "normal"), (12.1, "overweight"), (13.1, "obese"),
])
def test_whz_status(run, weight, status):
    r = run(weight_kg=weight)
    assert r["indicators"]["whz"]["status"] == status
    assert r["overall"] == status


def test_oedema_makes_sam_even_with_normal_z(run):
    r = run(weight_kg=9.0, oedema=True)
    assert r["indicators"]["whz"]["status"] == "SAM" and r["overall"] == "SAM"
    assert "OEDEMA_PRESENT" in warn_codes(r)


# ---------- lying / standing ----------
def test_adjust_function():
    assert adjust_length_height(80.0, "standing", 365) == (pytest.approx(80.7), 0.7)
    assert adjust_length_height(90.0, "lying", 800) == (pytest.approx(89.3), -0.7)
    assert adjust_length_height(80.0, "lying", 365) == (80.0, 0.0)
    assert adjust_length_height(90.0, "standing", 800) == (90.0, 0.0)


def test_standing_under_24_months_is_adjusted(run):
    r = run(position="standing", length_height_cm=80.0)
    assert r["measurement"]["length_height_cm_used"] == 80.7
    assert r["measurement"]["adjustment_cm"] == pytest.approx(0.7)
    assert r["indicators"]["haz"]["z"] == pytest.approx((80.7 / 80 - 1) / 0.05, abs=1e-3)
    assert "LENGTH_HEIGHT_ADJUSTED" in warn_codes(r)


def test_wfl_before_24_months_and_wfh_after(run):
    # 730 days -> weight-for-length table (fake M=10); 731 days -> weight-for-height (fake M=11)
    r730 = run(date_of_birth="2024-11-01", measurement_date="2026-11-01", position="lying",
               length_height_cm=85.0, weight_kg=9.0)
    assert r730["age_days"] == 730
    assert r730["indicators"]["whz"]["table"] == "wfl"
    assert r730["indicators"]["whz"]["z"] == pytest.approx(-1.0, abs=1e-3)
    r731 = run(date_of_birth="2024-11-01", measurement_date="2026-11-02", position="standing",
               length_height_cm=85.0, weight_kg=9.9)
    assert r731["age_days"] == 731
    assert r731["indicators"]["whz"]["table"] == "wfh"
    assert r731["indicators"]["whz"]["z"] == pytest.approx(-1.0, abs=1e-3)


# ---------- out of range and implausible ----------
def test_height_outside_wfl_table_skips_only_whz(run):
    r = run(length_height_cm=120.0)            # wfl table stops at 110 cm
    assert r["ok"] is True
    assert r["indicators"]["whz"]["z"] is None
    assert "OUT_OF_RANGE" in warn_codes(r, "whz")
    assert r["indicators"]["waz"]["z"] is not None
    assert r["overall"] is None


def test_oedema_with_whz_out_of_range_still_sam(run):
    assert run(length_height_cm=120.0, oedema=True)["overall"] == "SAM"


def test_implausible_height_warning(run):
    r = run(length_height_cm=10.0)
    assert "IMPLAUSIBLE_VALUE" in warn_codes(r, "haz")


# ---------- children above 5 years (WHO 2007) ----------
def old(run, **kw):
    base = dict(date_of_birth="2020-06-01", measurement_date="2026-06-01", position="standing",
                length_height_cm=110.0, weight_kg=18.0)
    base.update(kw)
    return run(**base)


def test_child_above_five_years_uses_who2007(run):
    r = old(run)
    assert r["ok"] and r["age_days"] == 2191
    ind = r["indicators"]
    assert ind["haz"]["z"] == pytest.approx(0.0, abs=1e-3)
    assert ind["waz"]["z"] == pytest.approx((18 / 20 - 1) / 0.1, abs=1e-3)
    assert ind["whz"]["z"] is None and ind["whz"]["status"] is None
    assert "WHZ_NOT_AVAILABLE" in warn_codes(r)
    assert all(ind[k]["reference"] == "who2007" for k in ("waz", "haz", "baz"))
    assert r["overall"] is None


def test_oedema_above_five_years_is_only_a_warning(run):
    r = old(run, oedema=True)
    assert r["overall"] is None
    assert "OEDEMA_PRESENT" in warn_codes(r)


def test_older_than_72_months_is_an_error(run):
    assert codes(run(date_of_birth="2019-01-01", measurement_date="2026-06-01")) == {"AGE_OUT_OF_RANGE"}


# ---------- input errors ----------
def test_missing_new_required_fields(run, fake_dir):
    r = assess_growth({"sex": "M", "date_of_birth": "2025-01-01", "measurement_date": "2026-01-01",
                       "weight_kg": 9.0})
    assert r["ok"] is False and codes(r) == {"MISSING_FIELD"}
    assert {e["field"] for e in r["errors"]} == {"length_height_cm", "position", "oedema"}


@pytest.mark.parametrize("field,value", [
    ("position", "sitting"), ("oedema", "yes"), ("oedema", 1), ("length_height_cm", 0),
    ("length_height_cm", "80"), ("weight_kg", -1), ("muac_mm", -5), ("muac_mm", "135"), ("sex", "x"),
])
def test_invalid_values(run, field, value):
    r = run(**{field: value})
    assert r["ok"] is False and codes(r) == {"INVALID_VALUE"}


@pytest.mark.parametrize("field", ["weight_kg", "length_height_cm", "muac_mm"])
@pytest.mark.parametrize("value", [float("inf"), float("-inf"), float("nan"), 10**400])
def test_nonfinite_and_unrepresentable_measurements_are_rejected(run, field, value):
    result = run(**{field: value})
    assert result["ok"] is False
    assert any(error["field"] == field and error["code"] == "INVALID_VALUE" for error in result["errors"])


def test_tiny_height_does_not_cause_division_by_zero(run):
    result = run(length_height_cm=1e-320)
    assert result["ok"] is False
    assert "INVALID_VALUE" in codes(result)


def test_dates(run):
    assert codes(run(measurement_date="2024-12-31")) == {"BEFORE_BIRTH"}
    assert codes(run(measurement_date="2027-01-01")) == {"FUTURE_DATE"}
    assert codes(run(date_of_birth="01-01-2025")) == {"INVALID_VALUE"}


def test_muac_is_stored_but_not_used(run):
    a, b = run(muac_mm=100), run()
    assert a["measurement"]["muac_mm"] == 100.0
    assert a["indicators"] == b["indicators"] and a["overall"] == b["overall"]


def test_missing_reference_files_raise(tmp_path):
    with pytest.raises(FileNotFoundError):
        assess_growth({"sex": "M", "date_of_birth": "2025-01-01", "measurement_date": "2026-01-01",
                       "weight_kg": 9.0, "length_height_cm": 80.0, "position": "lying", "oedema": False},
                      data_dir=tmp_path)
