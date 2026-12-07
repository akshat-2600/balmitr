import csv
from decimal import Decimal, InvalidOperation

from django.core.exceptions import ValidationError
from django.core.management.base import BaseCommand, CommandError
from django.db import transaction

from foods.models import FoodItem, NUTRIENTS

REQUIRED = {"food_id", "name_en", "name_hi", "group", "diet", "min_age_months", "season",
            "price_band", "tags", "allergens", "form_note", "nutrient_source", "reviewed", *NUTRIENTS}


def parse_file(path):
    items, seen = [], set()
    try:
        with open(path, encoding="utf-8-sig", newline="") as source:
            reader = csv.DictReader(source)
            if not reader.fieldnames or len(reader.fieldnames) != len(set(reader.fieldnames)) or not REQUIRED <= set(reader.fieldnames):
                raise CommandError("CSV is missing required columns or has duplicate headers.")
            for line, row in enumerate(reader, 2):
                try:
                    if None in row or any(value is None for value in row.values()):
                        raise ValueError("Malformed CSV row")
                    code = row["food_id"].strip()
                    if code in seen:
                        raise ValueError("Duplicate food ID")
                    seen.add(code)
                    if row["reviewed"].strip().lower() != "false":
                        raise ValueError("Imports must be unreviewed; review is performed separately")
                    def split(name):
                        return [part.strip() for part in row[name].split(";") if part.strip()]
                    data = {field: row[field].strip() for field in
                            ("name_en", "name_hi", "group", "diet", "price_band", "form_note", "nutrient_source")}
                    data.update(food_id=code, min_age_months=int(row["min_age_months"]), seasons=split("season"),
                                regions=split("regions") if "regions" in row else [], tags=split("tags"), allergens=split("allergens"))
                    for field in NUTRIENTS:
                        value = row[field].strip()
                        data[field] = Decimal(value) if value else None
                        if data[field] is not None and not data[field].is_finite():
                            raise ValueError("Nutrient values must be finite")
                    item = FoodItem(**data)
                    item.full_clean(validate_unique=False, validate_constraints=False)
                    items.append(item)
                except (ValueError, InvalidOperation, ValidationError) as exc:
                    raise CommandError(f"Invalid food CSV row {line}: {exc}") from exc
    except (OSError, UnicodeError, csv.Error) as exc:
        raise CommandError(f"Could not read food CSV: {exc}") from exc
    if not items:
        raise CommandError("Food CSV contains no records.")
    return items


class Command(BaseCommand):
    help = "Validate a UTF-8 food CSV. Supply --apply to import unreviewed rows."

    def add_arguments(self, parser):
        parser.add_argument("csv_path")
        parser.add_argument("--apply", action="store_true")

    def handle(self, *args, **options):
        items = parse_file(options["csv_path"])
        self.stdout.write(f"Validated {len(items)} unreviewed food rows.")
        if not options["apply"]:
            self.stdout.write("Dry run only: no database changes.")
            return
        with transaction.atomic():
            for item in items:
                existing = FoodItem.objects.select_for_update().filter(food_id=item.food_id).first()
                if existing and existing.reviewed:
                    raise CommandError(f"Reviewed food {item.food_id} cannot be overwritten; import rolled back.")
                fields = [f.name for f in FoodItem._meta.concrete_fields if f.name not in ("id", "food_id", "reviewed", "updated_at")]
                if existing:
                    fields.remove("price_band")  # Preserve the admin-managed local price band.
                FoodItem.objects.update_or_create(food_id=item.food_id, defaults={name: getattr(item, name) for name in fields})
        self.stdout.write("Import committed. Missing records were not deleted.")
