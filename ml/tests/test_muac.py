from datetime import date

import pytest

from balmitr_ml.muac import assess_muac, load_muac_rules

TODAY = date(2026, 12, 1)


@pytest.mark.parametrize("value,category", [
    (114.99, "muac_below_severe_threshold"),
    (115, "muac_in_moderate_range"),
    (124.99, "muac_in_moderate_range"),
    (125, "muac_at_or_above_moderate_threshold"),
])
def test_who_muac_cutoff_boundaries(value, category):
    result = assess_muac(value, "2024-01-01", "2025-01-01", today=TODAY)
    assert result["ok"] and result["category"] == category
    assert result["scope"] == "muac_only"
    assert result["review_status"] == "clinical_review_pending"


@pytest.mark.parametrize("measured,category", [
    ("2024-06-30", "outside_age_scope"),
    ("2024-07-01", "muac_below_severe_threshold"),
    ("2028-12-31", "muac_below_severe_threshold"),
    ("2029-01-01", "outside_age_scope"),
])
def test_age_boundaries_use_calendar_months(measured, category):
    result = assess_muac(110, "2024-01-01", measured, today=date(2030, 1, 1))
    assert result["ok"] and result["category"] == category


def test_leap_day_age_boundary():
    assert assess_muac(110, "2024-02-29", "2024-08-28", today=TODAY)["category"] == "outside_age_scope"
    assert assess_muac(110, "2024-02-29", "2024-08-29", today=TODAY)["category"] == "muac_below_severe_threshold"


@pytest.mark.parametrize("value", [None, True, "115", 0, -1, float("nan"), float("inf"), 10**400])
def test_invalid_measurements_are_rejected(value):
    assert assess_muac(value, "2024-01-01", "2025-01-01", today=TODAY)["ok"] is False


def test_date_and_configuration_errors_are_explicit():
    assert assess_muac(115, "2025-01-01", "2024-01-01", today=TODAY)["errors"][0]["code"] == "BEFORE_BIRTH"
    assert assess_muac(115, "2025-01-01", "2027-01-01", today=TODAY)["errors"][0]["code"] == "FUTURE_DATE"
    invalid = dict(load_muac_rules(), severe_below_mm=130)
    assert assess_muac(115, "2024-01-01", "2025-01-01", rules=invalid, today=TODAY)["errors"][0]["code"] == "INVALID_CONFIGURATION"


def test_configurable_cutoffs_are_not_hard_coded():
    custom = dict(load_muac_rules(), severe_below_mm=110, moderate_below_mm=120)
    assert assess_muac(110, "2024-01-01", "2025-01-01", rules=custom, today=TODAY)["category"] == "muac_in_moderate_range"
    assert assess_muac(120, "2024-01-01", "2025-01-01", rules=custom, today=TODAY)["category"] == "muac_at_or_above_moderate_threshold"
