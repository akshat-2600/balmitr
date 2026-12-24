"""Export explicitly mapped USDA records for offline research, not clinical use."""
import argparse
import csv
import hashlib
import json
from datetime import date
from decimal import Decimal, InvalidOperation
from pathlib import Path

NUTRIENTS = {
    "1008": ("energy_kcal_100g", "KCAL"),
    "1003": ("protein_g_100g", "G"),
    "1089": ("iron_mg_100g", "MG"),
    "1087": ("calcium_mg_100g", "MG"),
    "1106": ("vitamin_a_ug_100g", "UG"),
}
SOURCE_TYPES = {"foundation": "foundation_food", "sr_legacy": "sr_legacy_food"}


def _reader(path, required):
    stream = path.open(encoding="utf-8-sig", newline="")
    reader = csv.DictReader(stream)
    if not reader.fieldnames or not required.issubset(reader.fieldnames):
        stream.close()
        raise ValueError(f"Missing required columns in {path.name}")
    return stream, reader


def _checksum(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def extract(directory, mappings, *, data_type, release, retrieved_on):
    directory = Path(directory)
    if data_type not in SOURCE_TYPES or not isinstance(release, str) or not release.strip():
        raise ValueError("A supported data type and release are required")
    date.fromisoformat(retrieved_on)
    if not isinstance(mappings, list) or not mappings:
        raise ValueError("Provide at least one explicit food mapping")
    mapped, local_ids = {}, set()
    for row in mappings:
        if not isinstance(row, dict):
            raise ValueError("Each mapping must be an object")
        food_id, fdc_id, rationale = (row.get(k) for k in ("food_id", "fdc_id", "mapping_note"))
        if not isinstance(food_id, str) or not food_id.strip() or food_id != food_id.strip():
            raise ValueError("food_id must be non-empty and trimmed")
        if not isinstance(fdc_id, str) or not fdc_id.isascii() or not fdc_id.isdigit():
            raise ValueError("fdc_id must be a string containing digits")
        if not isinstance(rationale, str) or not rationale.strip():
            raise ValueError("mapping_note describing food and preparation is required")
        if food_id in local_ids or fdc_id in mapped:
            raise ValueError("Duplicate local food or USDA ID")
        local_ids.add(food_id)
        mapped[fdc_id] = {"food_id": food_id, "fdc_id": fdc_id, "mapping_note": rationale.strip(),
                          "mapping_reviewed": False, "nutrients": {name: None for name, _ in NUTRIENTS.values()}}

    food_path, nutrient_path, amounts_path = (directory / n for n in ("food.csv", "nutrient.csv", "food_nutrient.csv"))
    stream, reader = _reader(food_path, {"fdc_id", "data_type", "description"})
    with stream:
        for row in reader:
            if row["fdc_id"] in mapped:
                item = mapped[row["fdc_id"]]
                if "usda_description" in item or row["data_type"] != SOURCE_TYPES[data_type] or not row["description"].strip():
                    raise ValueError(f"Ambiguous or incorrect USDA food {row['fdc_id']}")
                item["usda_description"] = row["description"].strip()
    missing = [fdc_id for fdc_id, item in mapped.items() if "usda_description" not in item]
    if missing:
        raise ValueError(f"USDA food IDs not found: {', '.join(missing)}")

    stream, reader = _reader(nutrient_path, {"id", "unit_name"})
    units = {}
    with stream:
        for row in reader:
            if row["id"] in NUTRIENTS:
                if row["id"] in units:
                    raise ValueError("Duplicate nutrient metadata")
                units[row["id"]] = row["unit_name"].upper()
    if any(units.get(nid) != unit for nid, (_, unit) in NUTRIENTS.items()):
        raise ValueError("USDA nutrient IDs or units do not match expected definitions")

    seen = set()
    stream, reader = _reader(amounts_path, {"fdc_id", "nutrient_id", "amount"})
    with stream:
        for row in reader:
            fdc_id, nutrient_id = row["fdc_id"], row["nutrient_id"]
            if fdc_id not in mapped or nutrient_id not in NUTRIENTS:
                continue
            key = (fdc_id, nutrient_id)
            if key in seen:
                raise ValueError(f"Duplicate nutrient {nutrient_id} for food {fdc_id}")
            seen.add(key)
            if not row["amount"].strip():
                continue
            try:
                amount = Decimal(row["amount"])
                if not amount.is_finite() or amount < 0:
                    raise ValueError("Nutrient amount must be finite and non-negative")
            except InvalidOperation as exc:
                raise ValueError("Invalid nutrient amount") from exc
            mapped[fdc_id]["nutrients"][NUTRIENTS[nutrient_id][0]] = str(amount)

    return {"experimental": True, "source": "USDA FoodData Central", "data_type": data_type,
            "release": release.strip(), "retrieved_on": retrieved_on, "amount_basis": "per 100 g",
            "files_sha256": {p.name: _checksum(p) for p in (food_path, nutrient_path, amounts_path)},
            "foods": list(mapped.values())}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--directory", required=True)
    parser.add_argument("--mappings", required=True, help="JSON array of food_id, fdc_id and mapping_note objects")
    parser.add_argument("--data-type", choices=SOURCE_TYPES, required=True)
    parser.add_argument("--release", required=True)
    parser.add_argument("--retrieved-on", required=True, help="Download date in YYYY-MM-DD")
    parser.add_argument("--output", required=True, help="New output JSON path; existing files are not overwritten")
    args = parser.parse_args()
    try:
        with open(args.mappings, encoding="utf-8-sig") as stream:
            mappings = json.load(stream)
        result = extract(args.directory, mappings, data_type=args.data_type, release=args.release,
                         retrieved_on=args.retrieved_on)
        with open(args.output, "x", encoding="utf-8") as stream:
            json.dump(result, stream, ensure_ascii=False, indent=2, allow_nan=False)
            stream.write("\n")
    except (OSError, ValueError, csv.Error) as exc:
        parser.exit(2, f"Error: {exc}\n")
    print(f"Exported {len(result['foods'])} unreviewed mappings to {args.output}.")


if __name__ == "__main__":
    main()
