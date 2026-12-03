# LGD geography import

The `State`, `District` and `DevelopmentBlock` models hold LGD codes and relationships; they are separate from `Centre` until a centre-location workflow is defined. A block can be associated with multiple districts via `DevelopmentBlockDistrict`. The importer accepts three `.xlsx` exports with the title in row 1 and headers in row 2. It requires state code/name/local name/version/type, district code/name/parent state, and development-block code/name/local name/version/parent district/state. It preserves LGD codes as strings, validates duplicate block/district pairs and parent links, and handles Unicode names.

`import_lgd` is a dry run unless `--apply` is supplied. A write validates all files first, then uses one database transaction and upserts by code and link. Reimporting the same snapshot is idempotent. Records and links absent from an input are not deleted; this is not a complete historical/supersession policy. Updates may change existing names or parent assignments, so back up the database and review a source snapshot before applying to any non-disposable database.

The supplied block workbook lists block 2494 (Gobardhana) under both Baksa and Barpeta in Assam. It also lists block 701 (Bhinmal) under Nubra in Ladakh and Jalore in Rajasthan. The latter is a cross-state anomaly, not proof either mapping is correct. Dry run reports cross-state block codes and affected districts; `--apply` refuses to write if any are present unless `--allow-cross-state` explicitly acknowledges the reviewed mappings. That option preserves all listed links; it does not independently verify them. Obtain an authoritative corrected export or confirm the mapping with LGD before using it.

The three source workbooks were supplied outside the repository under `E:/Balmitr/data/lgd/`. Source: [Local Government Directory, Ministry of Panchayati Raj](https://panchayat.gov.in/lgd/). Record the actual download date, source URLs, reuse terms and source file hashes before deploying a dataset. The examples and tests are synthetic. No claims of independent official-data verification or a complete geography lifecycle are made.

With Docker Desktop running and the same Compose environment variables used for the existing development database, from `backend/`:

```powershell
docker compose up --build -d
docker compose exec web python manage.py makemigrations --check --dry-run --settings=config.settings.test
docker compose exec web python manage.py test tests.test_lgd_import --settings=config.settings.test
docker compose exec web python manage.py migrate
```

Migration writes to the configured development database; review its target and backup first. The files are outside the Docker build context, so mount their directory read-only for a one-off command:

```powershell
docker compose run --rm --no-deps -v "E:/Balmitr/data/lgd:/lgd:ro" web python manage.py import_lgd --states /lgd/lgd_states_raw.xlsx --districts /lgd/lgd_districts_raw.xlsx --blocks /lgd/lgd_blocks_raw.xlsx
```

After the dry-run output is reviewed and you explicitly want to change the configured database, repeat with `--apply` appended. Do not use real child data for development. Scope, data licensing and geography change management remain project decisions.
