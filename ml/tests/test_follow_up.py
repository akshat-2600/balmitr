import json

import pytest

from balmitr_ml.follow_up import RULES_PATH, follow_up_plan, intervention_outcome
from balmitr_ml.risk_history import summarize_risk


@pytest.mark.parametrize("level,due", [
    ("high", "2027-01-01"), ("watch", "2027-01-07"), ("low", None), ("unknown", None),
])
def test_fixture_requires_explicit_opt_in(level, due):
    blocked = follow_up_plan(level, "2026-12-31")
    assert blocked["status"] == "review_required" and blocked["due_on"] is None
    plan = follow_up_plan(level, "2026-12-31", allow_provisional=True)
    assert plan["due_on"] == due
    assert plan["status"] == ("scheduled" if due else "not_scheduled")
    assert plan["provisional"] is True


def test_custom_schedule_and_replay(tmp_path):
    rules = json.loads(RULES_PATH.read_text(encoding="utf-8"))
    rules["interval_days"]["watch"] = 0
    path = tmp_path / "rules.json"
    path.write_text(json.dumps(rules), encoding="utf-8")
    first = follow_up_plan("watch", "2028-02-29", rules_path=path, allow_provisional=True)
    assert first["due_on"] == "2028-02-29"
    assert first == follow_up_plan("watch", "2028-02-29", rules_path=path, allow_provisional=True)


@pytest.mark.parametrize("interval", [-1, True, 2.5, "5", 10**12])
def test_invalid_intervals(tmp_path, interval):
    rules = json.loads(RULES_PATH.read_text(encoding="utf-8"))
    rules["interval_days"]["high"] = interval
    path = tmp_path / "rules.json"
    path.write_text(json.dumps(rules), encoding="utf-8")
    with pytest.raises(ValueError):
        follow_up_plan("high", "2026-12-31", rules_path=path, allow_provisional=True)


def test_bad_level_and_date():
    with pytest.raises(ValueError):
        follow_up_plan("urgent", "2026-01-01")
    with pytest.raises(ValueError):
        follow_up_plan("watch", "2026-02-29")


def test_existing_risk_contract():
    plan = follow_up_plan(summarize_risk([])["level"], "2026-01-01", allow_provisional=True)
    assert plan["status"] == "not_scheduled"


def test_closest_pair_in_any_order_and_exclude_same_day(run):
    visits = [(day, run(measurement_date=day, weight_kg=kg)) for day, kg in [
        ("2026-03-01", 10), ("2026-01-15", 8), ("2026-02-01", 9.5),
        ("2026-01-01", 9), ("2025-12-01", 8),
    ]]
    result = intervention_outcome(visits, "2026-01-15")
    assert result == intervention_outcome(reversed(visits), "2026-01-15")
    assert result["status"] == "available" and result["days_between"] == 31
    assert result["z_change"] == {"waz": 0.5, "haz": 0.0, "whz": 0.5}


def test_missing_duplicate_and_invalid_neighbour(run):
    visits = [("2026-01-01", run())]
    assert intervention_outcome(visits, "2026-01-15")["status"] == "insufficient_data"
    with pytest.raises(ValueError):
        intervention_outcome(visits * 2, "2026-01-15")
    visits.extend([("2026-02-01", None), ("2026-03-01", run(measurement_date="2026-03-01"))])
    assert intervention_outcome(visits, "2026-01-15")["status"] == "unusable_assessment"


def test_reference_and_quality_guards(run):
    after = run(measurement_date="2026-02-01")
    visits = [("2026-01-01", run()), ("2026-02-01", after)]
    after["indicators"]["whz"]["table"] = "other"
    assert "whz" not in intervention_outcome(visits, "2026-01-15")["z_change"]
    after["reference_version"] = "different"
    assert intervention_outcome(visits, "2026-01-15")["status"] == "incompatible_reference"
    after["warnings"] = [{"code": "IMPLAUSIBLE_VALUE"}]
    assert intervention_outcome(visits, "2026-01-15")["status"] == "unusable_assessment"


def test_short_interval(run):
    visits = [("2026-01-01", run()), ("2026-01-03", run(measurement_date="2026-01-03"))]
    assert intervention_outcome(visits, "2026-01-02")["status"] == "interval_too_short"
