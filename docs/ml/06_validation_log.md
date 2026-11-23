# Week 4 – Weight-for-Age: What Was Built and How I Check It (Student 5)

## 1. What is new
| File | What it does |
|---|---|
| `ml/balmitr_ml/age.py` | Age in days between birth date and measurement date |
| `ml/balmitr_ml/config.py` | Reads `thresholds.json`; gives weight-for-age status and the "typing mistake" check |
| `ml/balmitr_ml/growth.py` | `assess_growth(data)` version 0.2: weight-for-age only |
| `ml/scripts/check_against_who_sd_columns.py` | Checks our maths against numbers published by WHO in the same Excel file |
| `ml/tests/` | Tests for age, status cut-offs, errors, and (when data is added) WHO checks |

## 2. How to call it
```python
from balmitr_ml import assess_growth
result = assess_growth({
    "sex": "F",
    "date_of_birth": "2025-01-01",
    "measurement_date": "2026-01-01",
    "weight_kg": 9.0,
})
```
Good result: `ok: True`, `age_days`, `age_months`, `indicators.waz` (`z`, `status`), `warnings`, `engine_version`, `reference_version`, `overall: None` (filled in Weeks 5-6).
Error result: `ok: False` and `errors` with codes `MISSING_FIELD`, `INVALID_VALUE`, `BEFORE_BIRTH`, `FUTURE_DATE`, `AGE_OUT_OF_RANGE`.

Changes from the Week 2 spec (tell S3 and S4):
- `warnings` is a list of small objects: `{"indicator": "waz", "code": "IMPLAUSIBLE_VALUE", "message": "..."}`.
- Only weight-for-age is calculated for now. Other indicators are added in Weeks 5-6.
- Age above 5 years (1856 days) gives `z: null` and the warning `NEEDS_WHO2007` until Week 5.
- Age above 72 months is an error `AGE_OUT_OF_RANGE`.
- The status uses the z-score rounded to 6 decimals, so tiny computer rounding does not change a status at the cut-offs.

## 3. Check 1 – WHO's own numbers (do this first)
The WHO expanded Excel files also list the weight at -3, -2, -1, 0, +1, +2 and +3 SD. The script recomputes them from L, M, S and compares.
```bash
cd ml
python scripts/check_against_who_sd_columns.py ~/Downloads/wfa-boys-zscore-expanded-tables.xlsx
python scripts/check_against_who_sd_columns.py ~/Downloads/wfa-girls-zscore-expanded-tables.xlsx
```
Pass means: `Over tolerance: 0`. If there are mismatches, do not go on. Send me the first lines it prints.

## 4. Check 2 – WHO software (needs 10 cases)
1. Install the WHO Anthro software (search "WHO Anthro software" on who.int) and use its individual assessment.
2. Enter at least 10 children and write down the weight-for-age z-score it shows. Suggested cases:
   - a boy and a girl on the birth day (day 0)
   - ages of about 1, 6, 12, 24, 36, 48 and 60 months
   - one very low weight (z below -3) and one very high weight (z above +3)
3. Copy them into `ml/tests/who_reference_cases.csv`. Use only numbers you got from the WHO software.
4. Run `pytest`. A case passes if our z-score is within 0.01 of the WHO software.

| # | Sex | Birth date | Measured on | Weight kg | WHO software z | Our z | Difference | OK? |
|---|---|---|---|---|---|---|---|---|
| 1 | | | | | | | | |
| 2 | | | | | | | | |
| 3 | | | | | | | | |
| 4 | | | | | | | | |
| 5 | | | | | | | | |
| 6 | | | | | | | | |
| 7 | | | | | | | | |
| 8 | | | | | | | | |
| 9 | | | | | | | | |
| 10 | | | | | | | | |

If differences are larger than 0.01 at certain ages only, the likely cause is how the WHO software counts age. Note the ages and tell me; we fix it in the age function.

## 5. Week 4 checklist
- [ ] Both WHO weight-for-age tables converted to CSV and committed (WHO public data)
- [ ] `pytest` passes with no skipped real-table tests
- [ ] Check 1 passes for boys and girls
- [ ] At least 10 WHO software cases in `who_reference_cases.csv` and passing
- [ ] Validation table above filled in
- [ ] Message sent to S3 and S4
- [ ] Pull request opened
