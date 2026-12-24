"""Checks on the food list loader and on the starter food list."""
import pytest

from balmitr_ml.food import suggest_foods
from balmitr_ml.foods import GROUPS, NUTRIENT_COLS, load_foods

HEADER = ("food_id,name_en,name_hi,group,diet,min_age_months,season,price_band,tags,allergens,form_note,"
          "energy_kcal_100g,protein_g_100g,iron_mg_100g,calcium_mg_100g,vitamin_a_ug_100g,nutrient_source,reviewed\n")


def write(tmp_path, *rows, header=HEADER):
    p = tmp_path / "foods.csv"
    p.write_text(header + "".join(r + "\n" for r in rows), encoding="utf-8")
    return p


GOOD = "rice,Rice,चावल,cereal_millet,veg,6,all,low,,,,,,,,,,false"


def test_loader_reads_a_good_row(tmp_path):
    foods = load_foods(write(tmp_path, GOOD))
    assert foods[0]["food_id"] == "rice" and foods[0]["min_age_months"] == 6
    assert foods[0]["seasons"] == {"all"} and foods[0]["nutrients"] is None and foods[0]["reviewed"] is False


@pytest.mark.parametrize("row,fragment", [
    ("rice,Rice,x,bad_group,veg,6,all,low,,,,,,,,,,false", "group"),
    ("rice,Rice,x,cereal_millet,vegan,6,all,low,,,,,,,,,,false", "diet"),
    ("rice,Rice,x,cereal_millet,veg,six,all,low,,,,,,,,,,false", "min_age_months"),
    ("rice,Rice,x,cereal_millet,veg,6,spring,low,,,,,,,,,,false", "season"),
    ("rice,Rice,x,cereal_millet,veg,6,all,cheap,,,,,,,,,,false", "price_band"),
    ("rice,Rice,x,cereal_millet,veg,6,all,low,,,,,,,,,,maybe", "reviewed"),
    ("rice,Rice,x,cereal_millet,veg,6,all,low,,,,350,,,,,,false", "nutrient_source"),
    ("rice,Rice,x,cereal_millet,veg,6,all,low,,,,abc,,,,,src,false", "energy_kcal_100g"),
    ("rice,Rice,x,cereal_millet,veg,6,all,low,,,,NaN,,,,,src,false", "energy_kcal_100g"),
    ("rice,Rice,x,cereal_millet,veg,6,all,low,,,,-1,,,,,src,false", "energy_kcal_100g"),
])
def test_loader_rejects_bad_rows(tmp_path, row, fragment):
    with pytest.raises(ValueError) as e:
        load_foods(write(tmp_path, row))
    assert fragment in str(e.value) and "row 2" in str(e.value)


def test_duplicate_id_and_missing_columns(tmp_path):
    with pytest.raises(ValueError, match="duplicate"):
        load_foods(write(tmp_path, GOOD, GOOD))
    with pytest.raises(ValueError, match="missing columns"):
        load_foods(write(tmp_path, "a,b", header="food_id,name_en\n"))


def test_nutrients_with_source_are_kept(tmp_path):
    row = "rice,Rice,x,cereal_millet,veg,6,all,low,,,,100,2,,,,my source,false"
    f = load_foods(write(tmp_path, row))[0]
    assert f["nutrients"] == {"energy_kcal_100g": 100.0, "protein_g_100g": 2.0}
    assert f["nutrient_source"] == "my source"


# ---------- the real starter list ----------
def test_starter_list_is_valid():
    foods = load_foods()
    assert len(foods) >= 30
    assert {f["group"] for f in foods} == GROUPS
    assert all(f["name_hi"] for f in foods)


def test_starter_list_never_has_numbers_without_a_source():
    for f in load_foods():
        if f["nutrients"]:
            assert f["nutrient_source"], f["food_id"]
        assert set(f["nutrients"] or {}) <= set(NUTRIENT_COLS)


def test_starter_list_contains_no_nutrient_values_and_is_unreviewed():
    foods = load_foods()
    assert all(f["nutrients"] is None and not f["nutrient_source"] for f in foods)
    assert all(f["reviewed"] is False for f in foods)


@pytest.mark.parametrize("age,diet", [(7, "veg"), (12, "veg"), (30, "veg"), (30, "egg"), (60, "nonveg")])
def test_starter_list_fills_every_slot(age, diet):
    r = suggest_foods({"age_months": age, "diet": diet})
    assert r["mode"] == "suggest" and r["missing_slots"] == []
