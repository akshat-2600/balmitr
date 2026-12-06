"""Tests for assess_risk. Uses FAKE WHO tables (conftest.py). With them: weight 8 kg -> waz -2,
7 kg -> -3; weight-for-length uses the same numbers at 12 months."""
import pytest

from balmitr_ml.risk import assess_risk
from balmitr_ml.trend import history_item_from_assessment, trend


def reasons(r):
    return [x["code"] for x in r["reasons"]]


def test_normal_child_is_low(run):
    r = assess_risk(run(weight_kg=9.0))
    assert r["ok"] and r["level"] == "low" and r["method"] == "rules"
    assert r["reasons"] == [] and r["recommended_actions"] == [] and r["priority_score"] == 0
    assert r["rules_provisional"] is True and r["check_measurement"] is False


def test_sam_by_z_is_high_and_asks_for_checks(run):
    r = assess_risk(run(weight_kg=6.9))
    assert r["level"] == "high" and reasons(r)[0] == "SAM"
    assert r["recommended_actions"] == ["DO_APPETITE_TEST_AND_MEDICAL_CHECK"]


@pytest.mark.parametrize("follow_up,action", [
    ({"appetite_test": "fail", "medical_complication": False}, "REFER_NRC"),
    ({"appetite_test": "pass", "medical_complication": True}, "REFER_NRC"),
    ({"appetite_test": "pass", "medical_complication": False}, "COMMUNITY_MANAGEMENT_SAM"),
    ({"appetite_test": "not_done"}, "DO_APPETITE_TEST_AND_MEDICAL_CHECK"),
    ({}, "DO_APPETITE_TEST_AND_MEDICAL_CHECK"),
])
def test_sam_actions(run, follow_up, action):
    assert assess_risk(run(weight_kg=6.9), follow_up=follow_up)["recommended_actions"] == [action]


def test_oedema_is_sam_high(run):
    r = assess_risk(run(weight_kg=9.0, oedema=True))
    assert r["level"] == "high" and "SAM" in reasons(r)


def test_mam_is_high_with_community_action(run):
    r = assess_risk(run(weight_kg=7.9))
    assert r["level"] == "high" and "MAM" in reasons(r) and r["recommended_actions"] == ["COMMUNITY_MANAGEMENT_MAM"]


def test_moderate_underweight_or_stunted_is_watch(run):
    r = assess_risk(run(weight_kg=9.0, length_height_cm=71.9))      # stunted only
    assert r["level"] == "watch" and reasons(r) == ["stunted"]


def test_overweight_is_watch(run):
    assert assess_risk(run(weight_kg=12.1))["level"] == "watch"


def test_severe_underweight_without_sam_needs_review(run):
    # fake whz table equals waz here, so use a taller child to keep whz normal
    r = assess_risk(run(weight_kg=6.9, length_height_cm=60.0))
    assert "severely_underweight" in reasons(r) and r["level"] == "high"


def test_implausible_indicator_is_ignored_and_flagged(run):
    r = assess_risk(run(weight_kg=2.0, length_height_cm=60.0))      # waz about -8: typing mistake
    assert r["check_measurement"] is True and "REMEASURE" in r["recommended_actions"]
    assert "severely_underweight" not in reasons(r) and "CHECK_MEASUREMENT" in reasons(r)


def test_trend_flags_raise_watch(run):
    a = history_item_from_assessment(run(weight_kg=9.0, measurement_date="2025-12-01"), "2025-12-01")
    b = history_item_from_assessment(run(weight_kg=9.0, measurement_date="2026-01-01"), "2026-01-01")
    r = assess_risk(run(weight_kg=9.0), trend=trend([a, b]))
    assert r["level"] == "watch" and "WEIGHT_UNCHANGED" in reasons(r)


def test_faltering_and_status_worsened(run):
    items = [history_item_from_assessment(run(weight_kg=w, measurement_date=d), d)
             for w, d in [(9.0, "2025-10-01"), (9.0, "2025-11-01"), (8.9, "2025-12-01"), (7.5, "2026-01-01")]]
    r = assess_risk(run(weight_kg=7.5), trend=trend(items))
    assert {"GROWTH_FALTERING_SUSPECTED", "STATUS_WORSENED"} <= set(reasons(r))


def test_overdue_follow_up(run):
    r = assess_risk(run(weight_kg=9.0), follow_up={"overdue_follow_up": True})
    assert r["level"] == "watch" and reasons(r) == ["OVERDUE_FOLLOW_UP"]


def test_unknown_when_no_valid_indicator(run):
    r = assess_risk(run(length_height_cm=120.0, weight_kg=9.0, date_of_birth="2025-01-01"))
    assert r["level"] in ("low", "watch")           # waz/haz still exist, so not unknown
    empty = {"ok": True, "indicators": {k: {"z": None, "status": None} for k in ("waz", "haz", "whz", "baz")},
             "overall": None, "warnings": [], "measurement": {}}
    r2 = assess_risk(empty)
    assert r2["level"] == "unknown" and reasons(r2) == ["NOT_ENOUGH_DATA"]


def test_priority_order_sam_above_mam_above_watch(run):
    sam = assess_risk(run(weight_kg=6.9))["priority_score"]
    mam = assess_risk(run(weight_kg=7.9))["priority_score"]
    watch = assess_risk(run(weight_kg=12.1))["priority_score"]
    assert sam > mam > watch > 0


@pytest.mark.parametrize("bad", [None, {}, {"ok": False, "errors": []}, "x"])
def test_bad_input(bad):
    r = assess_risk(bad)
    assert r["ok"] is False and r["errors"][0]["code"] == "INVALID_INPUT"


def test_old_child_has_no_whz_but_still_gets_a_level(run):
    r = assess_risk(run(date_of_birth="2020-06-01", measurement_date="2026-06-01", position="standing",
                        length_height_cm=110.0, weight_kg=18.0))
    assert r["ok"] and r["level"] in ("low", "watch", "high")
