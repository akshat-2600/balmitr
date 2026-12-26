"""Provisional screening summary for a chronological sequence of growth results."""
from .risk import assess_risk, load_risk_rules
from .trend import history_item_from_assessment, trend


def summarize_risk(visits):
    rules = load_risk_rules()
    unknown = dict(method="rules", model_version=rules["rules_version"], level="unknown", score=0,
                   explanation={"trend": "unknown", "factors": [
                       {"code": "NOT_ENOUGH_DATA", "text": "Insufficient valid growth data."}]})
    if not visits:
        return unknown
    history = []
    try:
        for day, result in visits:
            if not isinstance(result, dict) or result.get("ok") is not True:
                return unknown
            if any(w["code"] == "IMPLAUSIBLE_VALUE" for w in result.get("warnings", [])):
                return unknown
            history.append(history_item_from_assessment(result, day))
        changes = trend(history)
        if not changes["ok"]:
            return unknown
        risk = assess_risk(visits[-1][1], trend=changes, rules=rules)
        if not risk["ok"] or risk["level"] == "unknown":
            return unknown
        direction = "unknown"
        if len(history) > 1 and not any(f["code"] == "INTERVAL_TOO_SHORT" for f in changes["flags"]):
            delta = changes["weight_change_kg"]
            direction = "up" if delta > 0 else "down" if delta < 0 else "steady"
        labels = {"SAM": "Severe acute growth flag", "MAM": "Moderate acute growth flag",
                  "CHECK_MEASUREMENT": "Measurement quality flag"}
        factors = [{"code": r["code"], "text": labels.get(r["code"], r["text"])} for r in risk["reasons"]]
        return dict(method="rules", model_version=risk["rules_version"], level=risk["level"],
                    score=risk["priority_score"], explanation={"trend": direction, "factors": factors})
    except (KeyError, AttributeError, TypeError, ValueError, ArithmeticError):
        return unknown
