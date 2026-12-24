"""Run a synthetic-only calculation on an unreviewed USDA extract."""
import argparse
import json
from decimal import Decimal, InvalidOperation

from balmitr_ml.nutrient_gap import evaluate_nutrient_gaps


def demo(extract):
    if (not isinstance(extract, dict) or extract.get("experimental") is not True or
            extract.get("source") != "USDA FoodData Central" or not isinstance(extract.get("foods"), list)):
        raise ValueError("Expected an experimental USDA extraction")
    candidates = []
    for item in extract["foods"]:
        if not isinstance(item, dict) or not isinstance(item.get("nutrients"), dict):
            raise ValueError("Invalid extracted food")
        values = {}
        for key, value in item["nutrients"].items():
            if value is not None:
                try:
                    values[key] = float(Decimal(value))
                except (InvalidOperation, TypeError, ValueError, OverflowError) as exc:
                    raise ValueError("Invalid nutrient value") from exc
        candidates.append({"food_id": item.get("food_id"), "nutrient_source": "USDA FoodData Central; unreviewed mapping",
                           "portion_g": 100, "nutrients": values})
    result = evaluate_nutrient_gaps(
        age_months=12,
        bands=[{"min_months": 0, "max_months_exclusive": 100, "source": "INVENTED TEST VALUES",
                "targets": {"energy_kcal_100g": 100, "protein_g_100g": 10}}],
        intake={"energy_kcal_100g": 50, "protein_g_100g": 5}, candidates=candidates,
    )
    result["notice"] = "SYNTHETIC DEMO ONLY: invented targets, intake, age and portions; not food advice."
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("extract", help="JSON file produced by extract_usda_foods.py")
    args = parser.parse_args()
    try:
        with open(args.extract, encoding="utf-8-sig") as stream:
            result = demo(json.load(stream))
        print(json.dumps(result, indent=2, ensure_ascii=False, allow_nan=False))
    except (OSError, ValueError, TypeError) as exc:
        parser.exit(2, f"Error: {exc}\n")


if __name__ == "__main__":
    main()
