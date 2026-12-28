import pytest

from experiments.validate_week15 import evaluate


CASE = {
    "measurement": {"sex": "M", "date_of_birth": "2025-01-01", "measurement_date": "2025-01-01",
                    "weight_kg": 3.3, "length_height_cm": 49.9, "position": "lying", "oedema": False},
    "preferences": {"diet": "veg", "exclude_allergens": [], "exclude_food_ids": []},
    "risk": "low", "mode": "none", "food_ids": [],
}


def test_single_visit_report_counts_joint_disagreements():
    assert evaluate([CASE])["joint_matches"] == 1
    result = evaluate([dict(CASE, risk="watch", mode="suggest", food_ids=["rice"])])
    assert result["cases"] == 1
    assert result["risk_matches"] == result["mode_matches"] == result["food_set_matches"] == 0
    assert result["joint_matches"] == 0
    assert "measurement" not in result


@pytest.mark.parametrize("cases", [
    [], [CASE, CASE], [dict(CASE, name="private")], [dict(CASE, preferences={"age_months": 18})],
    [dict(CASE, food_ids=["not-a-food"])], [dict(CASE, risk="unlabelled")],
])
def test_invalid_cases_are_never_counted(cases):
    with pytest.raises(ValueError):
        evaluate(cases)
