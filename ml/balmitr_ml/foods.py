"""Loads and checks the food list (reference_data/foods/foods_starter.csv).

The list has food names, groups, age limits, allergens and simple tags. It has NO nutrient
numbers. NIN has not authorized IFCT use for this product. If a nutrient
number is filled in, nutrient_source must say where it came from.
All rows start with reviewed=false until the domain expert approves them.
"""
import csv
from math import isfinite
from pathlib import Path

FOODS_PATH = Path(__file__).parent / "reference_data" / "foods" / "foods_starter.csv"

GROUPS = {"cereal_millet", "pulse_legume", "milk_dairy", "egg", "vegetable_green_leafy",
          "vegetable_other", "fruit", "nuts_oilseed", "fat_oil"}
DIETS = {"veg", "egg", "nonveg"}
PRICE_BANDS = ("low", "medium", "high")
SEASONS = {"summer", "monsoon", "winter"}
NUTRIENT_COLS = ["energy_kcal_100g", "protein_g_100g", "iron_mg_100g", "calcium_mg_100g",
                 "vitamin_a_ug_100g"]
REQUIRED = ["food_id", "name_en", "name_hi", "group", "diet", "min_age_months", "season",
            "price_band", "tags", "allergens", "form_note", "nutrient_source", "reviewed"] + NUTRIENT_COLS


def _split(text):
    return {x.strip() for x in (text or "").split(";") if x.strip()}


def load_foods(path=None):
    """Return a list of food dicts. Raises ValueError with the row number if a row is wrong."""
    foods, seen = [], set()
    with open(path or FOODS_PATH, newline="", encoding="utf-8-sig") as f:
        reader = csv.DictReader(f)
        missing = [c for c in REQUIRED if c not in (reader.fieldnames or [])]
        if missing:
            raise ValueError(f"food file is missing columns: {missing}")
        for n, r in enumerate(reader, start=2):
            def bad(msg):
                return ValueError(f"foods row {n} ({r.get('food_id')}): {msg}")
            fid = (r["food_id"] or "").strip()
            if not fid:
                raise bad("food_id is empty")
            if fid in seen:
                raise bad("duplicate food_id")
            seen.add(fid)
            if r["group"] not in GROUPS:
                raise bad(f"group must be one of {sorted(GROUPS)}")
            if r["diet"] not in DIETS:
                raise bad(f"diet must be one of {sorted(DIETS)}")
            if r["price_band"] not in PRICE_BANDS:
                raise bad(f"price_band must be one of {list(PRICE_BANDS)}")
            try:
                min_age = int(r["min_age_months"])
                if min_age < 0:
                    raise ValueError
            except ValueError:
                raise bad("min_age_months must be a whole number")
            seasons = _split(r["season"])
            if not seasons or (seasons != {"all"} and not seasons <= SEASONS):
                raise bad("season must be 'all' or a list of summer;monsoon;winter")
            if r["reviewed"].strip().lower() not in ("true", "false"):
                raise bad("reviewed must be true or false")
            nutrients = {}
            for col in NUTRIENT_COLS:
                val = (r[col] or "").strip()
                if val:
                    try:
                        nutrients[col] = float(val)
                        if not isfinite(nutrients[col]) or nutrients[col] < 0:
                            raise ValueError
                    except ValueError:
                        raise bad(f"{col} must be a number")
            if nutrients and not (r["nutrient_source"] or "").strip():
                raise bad("nutrient values need nutrient_source (where the numbers came from)")
            foods.append({
                "food_id": fid, "name_en": r["name_en"].strip(), "name_hi": r["name_hi"].strip(),
                "group": r["group"], "diet": r["diet"], "min_age_months": min_age,
                "seasons": seasons, "price_band": r["price_band"],
                "tags": _split(r["tags"]), "allergens": _split(r["allergens"]),
                "form_note": (r["form_note"] or "").strip(),
                "nutrients": nutrients or None,
                "nutrient_source": (r["nutrient_source"] or "").strip() or None,
                "reviewed": r["reviewed"].strip().lower() == "true",
            })
    return foods
