"""Tests for suggest_foods. Uses a SMALL FAKE food list made in the test (not the real list)."""
import pytest

from balmitr_ml.food import child_from_assessment, suggest_foods


def f(fid, group, **kw):
    base = {"food_id": fid, "name_en": fid.title(), "name_hi": fid, "group": group, "diet": "veg",
            "min_age_months": 6, "seasons": {"all"}, "price_band": "low", "tags": set(),
            "allergens": set(), "form_note": "", "nutrients": None, "nutrient_source": None,
            "reviewed": False}
    base.update(kw)
    return base


FOODS = [
    f("rice", "cereal_millet"), f("ragi", "cereal_millet", tags={"calcium_source"}),
    f("dal", "pulse_legume", tags={"protein_rich"}, price_band="medium"),
    f("curd", "milk_dairy", tags={"protein_rich", "calcium_source"}, allergens={"milk"}, price_band="medium"),
    f("egg", "egg", diet="egg", tags={"protein_rich"}),
    f("spinach", "vegetable_green_leafy", tags={"iron_source"}),
    f("mango", "fruit", seasons={"summer"}),
    f("banana", "fruit", price_band="medium"),
    f("ghee", "fat_oil", tags={"energy_dense"}, price_band="high", allergens={"milk"}),
    f("peanut", "nuts_oilseed", tags={"energy_dense", "protein_rich"}, min_age_months=12, allergens={"peanut"}),
]


def run(rotate=0, **child):
    child.setdefault("age_months", 18)
    return suggest_foods(child, foods=FOODS, rotate=rotate)


def ids(r, slot):
    return [x["food_id"] for x in r["suggestions"].get(slot, [])]


def all_ids(r):
    return {x["food_id"] for slot in r["suggestions"].values() for x in slot}


def test_under_six_months_gets_no_foods():
    r = run(age_months=5.9)
    assert r["ok"] and r["mode"] == "none" and r["message_codes"] == ["UNDER_6_MONTHS"] and r["suggestions"] == {}


def test_six_months_gets_foods():
    assert run(age_months=6)["mode"] == "suggest"


def test_sam_is_referred_not_fed_by_the_app():
    for child in ({"whz_status": "SAM"}, {"overall": "SAM"}):
        r = run(**child)
        assert r["mode"] == "refer" and r["message_codes"] == ["SAM_FOLLOW_PROTOCOL"] and r["suggestions"] == {}


def test_normal_child_gets_all_slots():
    r = run()
    assert r["mode"] == "suggest" and r["focus"] == [] and r["missing_slots"] == []
    assert list(r["suggestions"]) == ["staple", "protein", "vegetable", "fruit", "energy_boost"]
    assert r["rules_provisional"] is True


def test_age_limit():
    assert "peanut" not in all_ids(run(age_months=11)) and "peanut" in all_ids(run(age_months=12))


def test_diet_filter():
    assert "egg" not in all_ids(run(diet="veg"))
    assert "egg" in all_ids(run(diet="egg")) and "egg" in all_ids(run(diet="nonveg"))


@pytest.mark.parametrize("rotation", [0, 1, 17])
def test_normalized_exclusions_survive_rotation(rotation):
    result = run(rotate=rotation, exclude_allergens=[" Milk ", "PEANUT"], exclude_food_ids=[" RICE "])
    assert result["ok"] and "dal" in all_ids(result)
    assert all_ids(result).isdisjoint({"curd", "ghee", "peanut", "rice"})


def test_allergen_and_excluded_ids():
    r = run(exclude_allergens=["milk"], exclude_food_ids=["rice"])
    assert not {"curd", "ghee", "rice"} & all_ids(r)


def test_season_filter():
    assert "mango" not in all_ids(run(season="winter")) and "mango" in all_ids(run(season="summer"))
    assert "mango" in all_ids(run())      # no season given: not filtered


def test_price_filter():
    r = run(max_price_band="low")
    assert not {"dal", "curd", "banana", "ghee"} & all_ids(r)


def test_underweight_prefers_protein_and_energy():
    r = run(waz_status="moderately_underweight", exclude_food_ids=[], age_months=24)
    assert r["focus"] == ["underweight"]
    assert ids(r, "protein")[0] in {"dal", "curd"} and ids(r, "energy_boost")[0] == "peanut"
    assert r["suggestions"]["protein"][0]["reasons"][0] == "Helps with protein"


def test_stunted_prefers_calcium_and_protein():
    r = run(haz_status="stunted")
    assert r["focus"] == ["stunted"] and ids(r, "protein")[0] == "curd"


def test_mam_is_supplementary_and_severe_status_review():
    r = run(whz_status="MAM", waz_status="severely_underweight")
    assert r["mode"] == "suggest" and {"MAM_SUPPLEMENTARY_ONLY", "SEVERE_STATUS_REVIEW"} <= set(r["message_codes"])


def test_overweight_deprioritises_energy_dense():
    foods = [f("oil", "fat_oil", tags={"energy_dense"}), f("seed", "nuts_oilseed", price_band="medium")]
    normal = suggest_foods({"age_months": 24}, foods=foods)
    over = suggest_foods({"age_months": 24, "whz_status": "overweight"}, foods=foods)
    assert ids(normal, "energy_boost") == ["oil", "seed"] and ids(over, "energy_boost") == ["seed", "oil"]


def test_rotation_changes_order_not_set_and_is_deterministic():
    a, b = run(), run(rotate=1)
    assert ids(a, "staple") != ids(b, "staple") and set(ids(a, "staple")) == set(ids(b, "staple"))
    assert run(rotate=1) == b and run() == a


def test_top_n_and_missing_slots():
    assert len(ids(suggest_foods({"age_months": 24}, foods=FOODS, top_n=1), "staple")) == 1
    r = suggest_foods({"age_months": 24}, foods=[FOODS[0]])
    assert r["missing_slots"] == ["protein", "vegetable", "fruit", "energy_boost"]


def test_reviewed_flags():
    assert run()["all_reviewed"] is False
    reviewed = [dict(x, reviewed=True) for x in FOODS]
    assert suggest_foods({"age_months": 24}, foods=reviewed)["all_reviewed"] is True
    assert suggest_foods({"age_months": 24}, foods=FOODS, reviewed_only=True)["missing_slots"] == \
        ["staple", "protein", "vegetable", "fruit", "energy_boost"]


@pytest.mark.parametrize("child,code", [
    ({}, "MISSING_FIELD"), ({"age_months": -1}, "INVALID_VALUE"), ({"age_months": "9"}, "INVALID_VALUE"),
    ({"age_months": 9, "diet": "vegan"}, "INVALID_VALUE"), ({"age_months": 9, "season": "spring"}, "INVALID_VALUE"),
    ({"age_months": 9, "max_price_band": "cheap"}, "INVALID_VALUE"),
])
def test_input_errors(child, code):
    r = suggest_foods(child, foods=FOODS)
    assert r["ok"] is False and r["errors"][0]["code"] == code


@pytest.mark.parametrize("child", [
    None, [], {"age_months": float("inf")}, {"age_months": float("nan")}, {"age_months": 10 ** 1000},
    {"age_months": 12, "diet": []}, {"age_months": 12, "season": {}},
    {"age_months": 12, "exclude_allergens": "milk"},
    {"age_months": 12, "exclude_allergens": [None]},
    {"age_months": 12, "exclude_food_ids": [""]},
    {"age_months": 12, "waz_status": []},
])
def test_malformed_inputs_return_validation_errors(child):
    result = suggest_foods(child, foods=FOODS)
    assert result["ok"] is False and result["errors"]


@pytest.mark.parametrize("options", [
    {"top_n": 0}, {"top_n": True}, {"top_n": 101}, {"top_n": 1.5},
    {"rotate": -1}, {"rotate": 0.5}, {"rotate": True}, {"reviewed_only": "false"},
])
def test_invalid_ranking_options_return_validation_errors(options):
    result = suggest_foods({"age_months": 18}, foods=FOODS, **options)
    assert result["ok"] is False and result["errors"]


def test_child_from_assessment_and_starter_list(run):
    """run is the assess_growth fixture from conftest.py (fake WHO tables)."""
    result = run(weight_kg=7.5)        # low weight for the fake tables
    child = child_from_assessment(result, diet="veg", season="winter")
    assert child["age_months"] == result["age_months"] and child["diet"] == "veg"
    r = suggest_foods(child)           # real starter list
    assert r["mode"] in ("suggest", "refer")
