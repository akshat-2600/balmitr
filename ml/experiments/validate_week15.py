"""Offline single-visit rule evaluation. Print aggregate results only."""
import argparse
import json
from pathlib import Path

from balmitr_ml import __version__
from balmitr_ml.food import child_from_assessment, suggest_foods
from balmitr_ml.foods import load_foods
from balmitr_ml.growth import assess_growth
from balmitr_ml.risk import assess_risk, load_risk_rules


def evaluate(cases):
    foods = load_foods()
    catalogue = {row["food_id"] for row in foods}
    seen = set()
    counts = dict(cases=0, risk_matches=0, mode_matches=0, food_set_matches=0, joint_matches=0)
    for index, case in enumerate(cases, 1):
        try:
            if set(case) != {"measurement", "preferences", "risk", "mode", "food_ids"}:
                raise ValueError
            measurement = case["measurement"]
            if set(measurement) != {"sex", "date_of_birth", "measurement_date", "weight_kg",
                                    "length_height_cm", "position", "oedema"}:
                raise ValueError
            prefs = case["preferences"]
            if set(prefs) != {"diet", "exclude_allergens", "exclude_food_ids"} or not all(
                    isinstance(prefs[k], list) for k in ("exclude_allergens", "exclude_food_ids")):
                raise ValueError
            if case["risk"] not in ("low", "watch", "high", "unknown") or case["mode"] not in (
                    "none", "suggest", "refer"):
                raise ValueError
            expected = case["food_ids"]
            if (not isinstance(expected, list) or len(set(expected)) != len(expected)
                    or not set(expected) <= catalogue or (case["mode"] != "suggest" and expected)):
                raise ValueError
            key = json.dumps([measurement, prefs], sort_keys=True, allow_nan=False)
            if key in seen:
                raise ValueError
            seen.add(key)
            growth = assess_growth(measurement)
            if not growth["ok"]:
                raise ValueError
            risk = assess_risk(growth)
            meal = suggest_foods(child_from_assessment(growth, **prefs), foods=foods)
            if not risk["ok"] or not meal["ok"]:
                raise ValueError
        except (ValueError, KeyError, TypeError, OverflowError) as exc:
            raise ValueError(f"Invalid or duplicate validation case {index}") from exc
        selected = {f["food_id"] for slot in meal["suggestions"].values() for f in slot}
        risk_ok = risk["level"] == case["risk"]
        mode_ok = meal["mode"] == case["mode"]
        selection_ok = selected == set(expected)
        counts["cases"] += 1
        counts["risk_matches"] += risk_ok
        counts["mode_matches"] += mode_ok
        counts["food_set_matches"] += selection_ok
        counts["joint_matches"] += risk_ok and mode_ok and selection_ok
    if not seen:
        raise ValueError("No validation cases")
    return {"package": __version__, "rules": load_risk_rules()["rules_version"],
            "catalogue": "unreviewed starter", "recommender": meal["recommender_version"], **counts}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cases", type=Path, help="Private labelled JSONL, one case per line")
    args = parser.parse_args()
    try:
        with args.cases.open(encoding="utf-8-sig") as stream:
            report = evaluate(json.loads(line) for line in stream if line.strip())
    except (OSError, ValueError) as error:
        parser.error(str(error))
    print(json.dumps(report, sort_keys=True))
    return int(report["joint_matches"] != report["cases"])


if __name__ == "__main__":
    raise SystemExit(main())
