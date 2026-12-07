# Week 7 — food and recipe database (member 4)

`FoodItem` stores bilingual names, age, diet, food group, seasons, regions, indicative price band, tags, allergens, preparation notes and optional per-100g nutrient values. A nutrient source is mandatory when any value is entered. `Recipe` stores steps and an age range; `RecipeIngredient` connects foods with optional quantity and unit. Both food and recipes default to unreviewed, and the CSV importer does not mark items reviewed.

The importer accepts the member 5 starter CSV as UTF-8, defaults to validation only, and requires `--apply` for a transactional upsert. It never deletes missing items, preserves the admin-managed price band for existing foods and refuses to overwrite reviewed records. Source review, nutrient licensing and domain review are outstanding. The provisional starter list is not clinical advice; no food API or connection to recommendations is introduced by this work.

Use `python manage.py import_foods /path/to/foods_starter.csv` for a dry run and append `--apply` only after reviewing the file and applying migrations. The CSV needs the columns in `ml/balmitr_ml/reference_data/foods/foods_starter.csv`; optional `regions` is a semicolon-separated list. The admin screens are restricted by Django's existing staff permissions.

The user reported a successful growth-enabled Docker image build, Django system check, migration drift check, and all five `tests.test_week7_foods` tests. The starter CSV dry run validated 35 unreviewed rows; it did not write to the development database. Applying the migration and import against MySQL, integration with the recommendation service, and independent data and nutrition review remain outstanding.
