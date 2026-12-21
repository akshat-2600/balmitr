"""USDA importer checks with invented records; no nutrient values are real."""
import csv
import importlib.util
from pathlib import Path

import pytest


spec = importlib.util.spec_from_file_location("usda_extract", Path(__file__).resolve().parents[1] / "scripts" / "extract_usda_foods.py")
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


def write_csv(path, headers, rows):
    with path.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=headers)
        writer.writeheader()
        writer.writerows(rows)


@pytest.fixture
def usda(tmp_path):
    write_csv(tmp_path / "food.csv", ["fdc_id", "data_type", "description"],
              [{"fdc_id": "123", "data_type": "foundation_food", "description": "Synthetic cooked food"}])
    write_csv(tmp_path / "nutrient.csv", ["id", "unit_name"],
              [{"id": nutrient_id, "unit_name": unit} for nutrient_id, (_, unit) in module.NUTRIENTS.items()])
    write_csv(tmp_path / "food_nutrient.csv", ["fdc_id", "nutrient_id", "amount"],
              [{"fdc_id": "123", "nutrient_id": "1003", "amount": "4.20"}])
    return tmp_path


def run(path, mappings=None, **options):
    return module.extract(path, mappings or [{"food_id": "local", "fdc_id": "123", "mapping_note": "Synthetic mapping"}],
                          data_type=options.get("data_type", "foundation"), release="synthetic release", retrieved_on="2026-12-22")


def test_extract_keeps_missing_values_and_provenance(usda):
    result = run(usda)
    food = result["foods"][0]
    assert result["experimental"] and food["mapping_reviewed"] is False
    assert food["usda_description"] == "Synthetic cooked food"
    assert food["nutrients"]["protein_g_100g"] == "4.20"
    assert food["nutrients"]["energy_kcal_100g"] is None
    assert set(result["files_sha256"]) == {"food.csv", "food_nutrient.csv", "nutrient.csv"}
    assert all(len(value) == 64 for value in result["files_sha256"].values())


def test_rejects_wrong_dataset_and_missing_mappings(usda):
    with pytest.raises(ValueError):
        run(usda, data_type="sr_legacy")
    with pytest.raises(ValueError):
        run(usda, [{"food_id": "local", "fdc_id": "999", "mapping_note": "Missing"}])
    with pytest.raises(ValueError):
        run(usda, [{"food_id": "local", "fdc_id": "123", "mapping_note": ""}])


def test_rejects_duplicate_nutrients_and_nonfinite_values(usda):
    fields = ["fdc_id", "nutrient_id", "amount"]
    value = {"fdc_id": "123", "nutrient_id": "1003", "amount": "4"}
    write_csv(usda / "food_nutrient.csv", fields, [value, value])
    with pytest.raises(ValueError, match="Duplicate"):
        run(usda)
    write_csv(usda / "food_nutrient.csv", fields, [dict(value, amount="NaN")])
    with pytest.raises(ValueError):
        run(usda)


def test_rejects_mismatched_units(usda):
    write_csv(usda / "nutrient.csv", ["id", "unit_name"],
              [{"id": nutrient_id, "unit_name": "WRONG"} for nutrient_id in module.NUTRIENTS])
    with pytest.raises(ValueError, match="units"):
        run(usda)
