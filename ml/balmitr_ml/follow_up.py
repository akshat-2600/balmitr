"""Week 9 scheduling and descriptive comparisons. No persistence or clinical decisions."""
import json
from datetime import timedelta
from pathlib import Path

from .age import to_date
from .trend import history_item_from_assessment, trend

RULES_PATH = Path(__file__).parent / "config" / "follow_up_rules.json"
LEVELS = {"high", "watch", "low", "unknown"}


def follow_up_plan(level, assessed_on, *, rules_path=RULES_PATH, allow_provisional=False):
    """Use a stable source assessment date so replay cannot postpone a task."""
    day = to_date(assessed_on, "assessed_on")
    if not isinstance(level, str) or level not in LEVELS:
        raise ValueError("Unsupported risk level")
    with open(rules_path, encoding="utf-8") as stream:
        rules = json.load(stream)
    if not isinstance(rules, dict) or type(rules.get("provisional")) is not bool:
        raise ValueError("Expected explicit provisional status")
    version = rules.get("version")
    intervals = rules.get("interval_days")
    if not isinstance(version, str) or not version.strip() or len(version) > 64:
        raise ValueError("Invalid rule version")
    if not isinstance(intervals, dict) or set(intervals) != LEVELS:
        raise ValueError("Expected an interval or null for every risk level")
    for days in intervals.values():
        if days is not None and (type(days) is not int or days < 0):
            raise ValueError("Intervals must be non-negative whole days or null")
    plan = dict(level=level, rules_version=version, provisional=rules["provisional"],
                assessed_on=day.isoformat(), due_on=None)
    if rules["provisional"] and allow_provisional is not True:
        return dict(plan, status="review_required")
    if intervals[level] is None:
        return dict(plan, status="not_scheduled")
    try:
        due = day + timedelta(days=intervals[level])
    except OverflowError as exc:
        raise ValueError("Due date outside supported range") from exc
    return dict(plan, status="scheduled", due_on=due.isoformat())


def intervention_outcome(visits, intervention_date):
    """Compare nearest dated assessments strictly before and after an intervention.

    Accept one child's current (day, assess_growth result) pairs. Do not skip
    an invalid adjacent result to select a more distant measurement.
    """
    day = to_date(intervention_date, "intervention_date")
    dated = {}
    for raw_day, result in visits:
        measured = to_date(raw_day, "measurement_date")
        if measured in dated:
            raise ValueError("Provide one current assessment per measurement day")
        dated[measured] = result
    before = max((d for d in dated if d < day), default=None)
    after = min((d for d in dated if d > day), default=None)
    report = dict(before=before.isoformat() if before else None,
                  after=after.isoformat() if after else None, z_change=None)
    if not before or not after:
        return dict(report, status="insufficient_data")
    pair = [dated[before], dated[after]]
    for result in pair:
        if not isinstance(result, dict) or result.get("ok") is not True or result.get("warnings"):
            return dict(report, status="unusable_assessment")
    try:
        if any(r["measurement"]["oedema"] is not False for r in pair):
            return dict(report, status="unusable_assessment")
        versions = [r["reference_version"] for r in pair]
        if not versions[0] or versions[0] != versions[1]:
            return dict(report, status="incompatible_reference")
        items = [history_item_from_assessment(dated[d], d) for d in (before, after)]
        changes = trend(items)
        if not changes["ok"]:
            return dict(report, status="unusable_assessment")
        if any(f["code"] == "INTERVAL_TOO_SHORT" for f in changes["flags"]):
            return dict(report, status="interval_too_short")
        deltas = {}
        for key, value in changes["z_change"].items():
            first, second = (r["indicators"][key] for r in pair)
            if (first.get("reference") and first["reference"] == second.get("reference")
                    and first.get("table") == second.get("table") and value is not None):
                deltas[key] = value
    except (KeyError, TypeError, AttributeError, ArithmeticError):
        return dict(report, status="unusable_assessment")
    if not deltas:
        return dict(report, status="incompatible_reference")
    return dict(report, status="available", z_change=deltas, days_between=changes["days_between"])
