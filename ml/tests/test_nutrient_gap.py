"""All values here are synthetic software test fixtures, not dietary guidance."""
import pytest

from balmitr_ml.nutrient_gap import evaluate_nutrient_gaps, select_age_band


BANDS = [{"min_months": 6, "max_months_exclusive": 24, "source": "synthetic target",
          "targets": {"energy_kcal_100g": 100, "protein_g_100g": 10}},
         {"min_months": 24, "max_months_exclusive": 60, "source": "synthetic target 2",
          "targets": {"energy_kcal_100g": 200, "protein_g_100g": 20}}]
INTAKE = {"energy_kcal_100g": 50, "protein_g_100g": 5}


def candidate(food_id, energy, protein, portion=100):
    return {"food_id": food_id, "portion_g": portion, "nutrient_source": "synthetic food",
            "nutrients": {"energy_kcal_100g": energy, "protein_g_100g": protein}}


def test_age_band_boundaries_and_overlap():
    assert select_age_band(23.9, BANDS) == BANDS[0]
    assert select_age_band(24, BANDS) == BANDS[1]
    with pytest.raises(ValueError):
        select_age_band(60, BANDS)
    with pytest.raises(ValueError):
        select_age_band(12, BANDS + [BANDS[0]])


def test_ranking_caps_coverage_and_scales_portion():
    result = evaluate_nutrient_gaps(age_months=12, bands=BANDS, intake=INTAKE,
                                    candidates=[candidate("b", 100, 2, 50), candidate("a", 100, 10)])
    assert result["experimental"] is True
    assert result["gaps"] == {"energy_kcal_100g": 50, "protein_g_100g": 5}
    assert [item["food_id"] for item in result["ranked"]] == ["a", "b"]
    assert result["ranked"][0]["score"] == 1
    assert result["ranked"][1]["score"] == 0.6


def test_missing_values_do_not_become_zero():
    food = candidate("missing", 100, 10)
    del food["nutrients"]["protein_g_100g"]
    result = evaluate_nutrient_gaps(age_months=12, bands=BANDS, intake=INTAKE, candidates=[food])
    assert result["ranked"] == [] and result["excluded_missing_nutrients"] == ["missing"]
    with pytest.raises(ValueError):
        evaluate_nutrient_gaps(age_months=12, bands=BANDS, intake={"energy_kcal_100g": 0}, candidates=[])


@pytest.mark.parametrize("change", [{"portion_g": 0}, {"nutrient_source": ""},
                                   {"nutrients": {"energy_kcal_100g": float("nan"), "protein_g_100g": 1}}])
def test_invalid_candidate_values_fail_closed(change):
    with pytest.raises(ValueError):
        evaluate_nutrient_gaps(age_months=12, bands=BANDS, intake=INTAKE,
                               candidates=[dict(candidate("a", 1, 1), **change)])


def test_duplicate_foods_are_rejected():
    with pytest.raises(ValueError):
        evaluate_nutrient_gaps(age_months=12, bands=BANDS, intake=INTAKE,
                               candidates=[candidate("a", 1, 1), candidate("a", 1, 1)])
