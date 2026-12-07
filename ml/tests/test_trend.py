"""Tests for trend(). Weights and dates here are invented for testing the RULES only."""
import pytest

from balmitr_ml.trend import history_item_from_assessment, trend

RULES = {"provisional": True, "min_days_between_visits": 14,
         "height_decrease_tolerance_cm": 0.5, "faltering_consecutive_visits": 2}


def v(date, weight, **extra):
    return {"measurement_date": date, "weight_kg": weight, **extra}


def codes(r):
    return [f["code"] for f in r["flags"]]


def test_empty_and_single_visit():
    assert trend([], RULES) == {"ok": True, "visits_used": 0, "flags": [],
                                "note": "At least 2 visits are needed to see a trend"}
    r = trend([v("2026-01-01", 9.0)], RULES)
    assert r["ok"] and r["visits_used"] == 1 and r["flags"] == []


def test_normal_gain_has_no_flags():
    r = trend([v("2026-01-01", 9.0), v("2026-02-01", 9.4)], RULES)
    assert r["ok"] and r["days_between"] == 31
    assert r["weight_change_kg"] == pytest.approx(0.4)
    assert r["flags"] == [] and r["consecutive_weight_not_increased"] == 0


def test_weight_loss_and_unchanged():
    assert "WEIGHT_LOSS" in codes(trend([v("2026-01-01", 9.0), v("2026-02-01", 8.8)], RULES))
    assert "WEIGHT_UNCHANGED" in codes(trend([v("2026-01-01", 9.0), v("2026-02-01", 9.0)], RULES))


def test_unsorted_input_is_sorted():
    r = trend([v("2026-02-01", 9.4), v("2026-01-01", 9.0)], RULES)
    assert r["previous"]["date"] == "2026-01-01" and r["latest"]["date"] == "2026-02-01"
    assert r["weight_change_kg"] == pytest.approx(0.4)


def test_two_visits_in_a_row_without_gain_flags_faltering():
    r = trend([v("2026-01-01", 9.0), v("2026-02-01", 9.5), v("2026-03-01", 9.5), v("2026-04-01", 9.4)], RULES)
    assert r["consecutive_weight_not_increased"] == 2
    assert "GROWTH_FALTERING_SUSPECTED" in codes(r)


def test_one_miss_is_not_faltering():
    r = trend([v("2026-01-01", 9.0), v("2026-02-01", 9.5), v("2026-03-01", 9.5)], RULES)
    assert r["consecutive_weight_not_increased"] == 1
    assert "GROWTH_FALTERING_SUSPECTED" not in codes(r)


def test_gain_breaks_the_count():
    r = trend([v("2026-01-01", 9.0), v("2026-02-01", 8.9), v("2026-03-01", 9.5)], RULES)
    assert r["consecutive_weight_not_increased"] == 0


def test_visits_too_close_are_not_judged():
    r = trend([v("2026-01-01", 9.0), v("2026-01-10", 8.5)], RULES)
    assert codes(r) == ["INTERVAL_TOO_SHORT"]


def test_height_decrease_tolerance():
    base = [v("2026-01-01", 9.0, length_height_cm=80.0)]
    assert "HEIGHT_LOWER_THAN_BEFORE" in codes(trend(base + [v("2026-02-01", 9.4, length_height_cm=79.0)], RULES))
    assert "HEIGHT_LOWER_THAN_BEFORE" not in codes(trend(base + [v("2026-02-01", 9.4, length_height_cm=79.7)], RULES))
    r = trend(base + [v("2026-02-01", 9.4, length_height_cm=81.0)], RULES)
    assert r["height_change_cm"] == pytest.approx(1.0)


def test_status_worsened_improved_and_not_compared():
    a = v("2026-01-01", 9.0, waz=-1.5, waz_status="normal", whz_status="overweight", haz_status="stunted")
    b = v("2026-02-01", 9.4, waz=-2.4, waz_status="moderately_underweight", whz_status="normal",
          haz_status="normal")
    r = trend([a, b], RULES)
    assert r["status_change"] == {"waz": "worsened", "haz": "improved", "whz": "not_compared"}
    assert "WAZ_WORSENED" in codes(r) and "HAZ_WORSENED" not in codes(r)
    assert r["z_change"]["waz"] == pytest.approx(-0.9) and r["z_change"]["haz"] is None


def test_errors_are_reported_with_index():
    r = trend([v("2026-01-01", 9.0), v("bad", 9.0), v("2026-03-01", -1)], RULES)
    assert r["ok"] is False
    assert [(e["index"], e["field"]) for e in r["errors"]] == [(1, "measurement_date"), (2, "weight_kg")]


def test_duplicate_date_is_an_error():
    r = trend([v("2026-01-01", 9.0), v("2026-01-01", 9.1)], RULES)
    assert r["ok"] is False and r["errors"][0]["code"] == "DUPLICATE_DATE"


def test_rules_can_be_changed():
    loose = dict(RULES, min_days_between_visits=1)
    assert codes(trend([v("2026-01-01", 9.0), v("2026-01-05", 8.9)], loose)) == ["WEIGHT_LOSS"]


def test_default_rules_file_loads_and_is_marked_provisional():
    r = trend([v("2026-01-01", 9.0), v("2026-02-01", 9.4)])
    assert r["rules_provisional"] is True


def test_history_item_from_assessment(run):
    result = run(weight_kg=9.0, length_height_cm=80.0)
    item = history_item_from_assessment(result, "2026-01-01")
    assert item["measurement_date"] == "2026-01-01" and item["weight_kg"] == 9.0
    assert item["length_height_cm"] == 80.0 and item["waz_status"] == "normal"
    later = history_item_from_assessment(run(weight_kg=7.5, measurement_date="2026-02-01"), "2026-02-01")
    r = trend([item, later], RULES)
    assert r["ok"] and r["status_change"]["waz"] == "worsened"


@pytest.mark.parametrize("field", ["weight_kg", "length_height_cm", "waz", "haz", "whz"])
@pytest.mark.parametrize("value", [float("inf"), float("-inf"), float("nan"), 10**400])
def test_nonfinite_or_unrepresentable_values_return_error(field, value):
    row = v("2026-01-01", 9.0)
    row[field] = value
    result = trend([row], RULES)
    assert result["ok"] is False
    assert any(error["field"] == field and error["code"] == "INVALID_VALUE" for error in result["errors"])
