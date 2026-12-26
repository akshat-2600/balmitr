"""Rule-based risk level (no machine learning). Always available, also the fallback.

assess_risk(assessment, trend=None, follow_up=None) -> dict
  assessment : successful assess_growth() result
  trend      : optional trend() result
  follow_up  : optional dict with
               appetite_test        "pass" | "fail" | "not_done"
               medical_complication True | False | None
               overdue_follow_up    True | False
Levels (provisional, domain expert to confirm): high, watch, low, unknown.
Actions are CODES; the app shows protocol wording written with the domain expert.
"""
import json
from functools import lru_cache
from pathlib import Path

RULES_PATH = Path(__file__).parent / "config" / "risk_rules.json"


@lru_cache(maxsize=2)
def load_risk_rules(path=RULES_PATH):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def _bad_input(message):
    return {"ok": False, "errors": [{"field": "assessment", "code": "INVALID_INPUT", "message": message}]}


def assess_risk(assessment, trend=None, follow_up=None, rules=None):
    if not isinstance(assessment, dict) or assessment.get("ok") is not True or "indicators" not in assessment:
        return _bad_input("assessment must be a successful assess_growth() result")
    rules = rules or load_risk_rules()
    follow_up = follow_up or {}
    ind = assessment["indicators"]
    statuses = {
        "waz": ("normal", "moderately_underweight", "severely_underweight"),
        "haz": ("normal", "stunted", "severely_stunted"),
        "whz": ("normal", "SAM", "MAM", "overweight", "obese"),
    }
    if not isinstance(ind, dict) or any(
        not isinstance(ind.get(key), dict) or "status" not in ind[key]
        or ind[key]["status"] not in (*allowed, None)
        for key, allowed in statuses.items()
    ):
        return _bad_input("Missing or unsupported indicator status")
    implausible = {w["indicator"] for w in assessment.get("warnings", []) if w["code"] == "IMPLAUSIBLE_VALUE"}

    signals, check_measurement, used = set(), bool(implausible), 0
    for key in ("waz", "haz", "whz"):
        status = ind[key]["status"]
        if status is None:
            continue
        if key in implausible:            # WHO excludes implausible values; so do we
            continue
        used += 1
        if status not in ("normal", "info"):
            signals.add(status)
    if assessment.get("measurement", {}).get("oedema") and assessment["overall"] == "SAM":
        signals.add("SAM")
        used += 1

    if trend and trend.get("ok"):
        codes = {f["code"] for f in trend.get("flags", [])}
        for c in ("WEIGHT_LOSS", "WEIGHT_UNCHANGED", "GROWTH_FALTERING_SUSPECTED"):
            if c in codes:
                signals.add(c)
        if any(c.endswith("_WORSENED") for c in codes):
            signals.add("STATUS_WORSENED")
        if "HEIGHT_LOWER_THAN_BEFORE" in codes:
            check_measurement = True
    if follow_up.get("overdue_follow_up"):
        signals.add("OVERDUE_FOLLOW_UP")

    if signals & set(rules["high_if"]):
        level = "high"
    elif signals & set(rules["watch_if"]):
        level = "watch"
    elif used == 0:
        level = "unknown"
    else:
        level = "low"

    actions = []
    if "SAM" in signals:
        if follow_up.get("medical_complication") is True or follow_up.get("appetite_test") == "fail":
            actions.append("REFER_NRC")
        elif follow_up.get("medical_complication") is False and follow_up.get("appetite_test") == "pass":
            actions.append("COMMUNITY_MANAGEMENT_SAM")
        else:
            actions.append("DO_APPETITE_TEST_AND_MEDICAL_CHECK")
    elif "MAM" in signals:
        actions.append("COMMUNITY_MANAGEMENT_MAM")
    elif signals & {"severely_underweight", "severely_stunted", "GROWTH_FALTERING_SUSPECTED"}:
        actions.append("HEALTH_WORKER_REVIEW")
    if check_measurement:
        actions.append("REMEASURE")

    weights = rules["weights"]
    ordered = sorted(signals, key=lambda s: (-weights.get(s, 0), s))
    reasons = [{"code": s, "text": rules["reason_text"].get(s, s)} for s in ordered]
    if level == "unknown":
        reasons = [{"code": "NOT_ENOUGH_DATA", "text": "Not enough valid measurements to judge risk"}]
    if check_measurement:
        reasons.append({"code": "CHECK_MEASUREMENT", "text": "A measurement looks wrong; please re-measure"})

    return {
        "ok": True, "method": "rules", "rules_version": rules["rules_version"],
        "rules_provisional": bool(rules.get("provisional")),
        "level": level, "priority_score": sum(weights.get(s, 0) for s in signals),
        "reasons": reasons, "recommended_actions": actions, "check_measurement": check_measurement,
    }
