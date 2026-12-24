import importlib.util
from pathlib import Path

import pytest


spec = importlib.util.spec_from_file_location("demo_usda_gap", Path(__file__).resolve().parents[1] / "scripts" / "demo_usda_gap.py")
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


def test_demo_uses_synthetic_inputs_and_excludes_missing_nutrients():
    data = {"experimental": True, "source": "USDA FoodData Central", "foods": [
        {"food_id": "example", "nutrients": {"energy_kcal_100g": "25", "protein_g_100g": "4"}},
        {"food_id": "incomplete", "nutrients": {"energy_kcal_100g": None}},
    ]}
    result = module.demo(data)
    assert "SYNTHETIC DEMO ONLY" in result["notice"]
    assert result["target_source"] == "INVENTED TEST VALUES"
    assert result["ranked"][0]["food_id"] == "example"
    assert result["excluded_missing_nutrients"] == ["incomplete"]


def test_demo_rejects_non_usda_input():
    with pytest.raises(ValueError):
        module.demo({"experimental": True, "source": "Other", "foods": []})
