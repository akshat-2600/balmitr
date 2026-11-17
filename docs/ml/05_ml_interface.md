# BalMitr – ML / Calculator Interface (Week 2, Student 5)

How Student 3 and Student 4 use my code inside Django. Kept simple on purpose.

## 1. How it is packaged
- My code lives in the `ml/` folder as a normal Python package called `balmitr_ml`.
- The backend installs it with `pip install -e ../ml` (inside Docker: copy `ml/` and install it).
- It has **no internet calls and no database**. Backend gives it data, it returns results.

```
ml/
  balmitr_ml/
    growth.py        # z-scores and status
    risk.py          # risk level (Week 8)
    food.py          # food suggestions (Week 7)
    config/thresholds.json
    reference_data/  # WHO tables (CSV) + SOURCES.md
  tests/
  requirements.txt
```

## 2. Functions the backend can call

| Function | Used for | Ready |
|---|---|---|
| `assess_growth(data: dict) -> dict` | z-scores, status, warnings | Week 5 |
| `trend(history: list[dict]) -> dict` | gaining or losing since last visit | Week 6 |
| `suggest_foods(child: dict, foods: list[dict]) -> list[dict]` | food ideas | Week 7 |
| `assess_risk(assessment: dict, trend: dict) -> dict` | risk level and reasons | Week 8 |

Input and output of `assess_growth` are in `04_growth_calculator_spec.md`.

## 3. Rules for the functions
- Same input always gives the same output.
- Never crash on bad data. Return `{"ok": false, "errors": [...]}` instead.
- Always include `engine_version` and `reference_version` in the result.
- Backend saves these two versions with each assessment, so old results can be explained later.

## 4. Error format

```json
{
  "ok": false,
  "errors": [
    {"field": "measurement_date", "code": "BEFORE_BIRTH", "message": "Measurement date is before birth date"}
  ]
}
```

| Code | Meaning |
|---|---|
| `MISSING_FIELD` | A required field is missing |
| `BEFORE_BIRTH` | Measurement date before birth date |
| `FUTURE_DATE` | Measurement date in the future |
| `INVALID_VALUE` | Weight or height is zero, negative or not a number |
| `AGE_OUT_OF_RANGE` | Child older than 72 months |
| `OUT_OF_RANGE` | Length/height outside WHO table range (only that indicator is skipped) |

## 5. What each student does with it

| Student | What they do |
|---|---|
| S3 | Calls `assess_growth` when a measurement is saved; returns the result in the API |
| S4 | Saves the result: z-scores, status, warnings, `engine_version`, `reference_version`. Adds fields `oedema` and `position` (lying/standing) to the measurement table |
| S2 | Shows the saved status in the app. A quick offline estimate is only a "nice to have" |
| S1 | Shows status text and colour. Risk reasons come from `risk.reasons` |

## 6. Fields I need from S4 (send this message)
> Hi S4, for the growth calculator each measurement needs: weight (kg), length/height (cm), position (lying/standing), oedema (yes/no), measurement date, and optional MUAC (mm). The child needs date of birth and sex. I will return z-scores (waz, haz, whz, baz), status labels, warnings and the engine version. Please store those with each measurement. Details: docs/ml/04_growth_calculator_spec.md.

## 7. Questions for S3 (send this message)
> Hi S3, I will give you a Python package `balmitr_ml` with `assess_growth(dict) -> dict`. It has no internet or database use. Can you add `pip install -e ./ml` to the Docker setup? Please call it when a measurement is saved and store the full result.

## 8. Versioning
- Start at `0.1.0`. Change the **minor** number when output fields change, the **patch** number for bug fixes.
- If output fields change, I tell S3 and S4 before merging.

## 9. Week 2 checklist
- [ ] `04_growth_calculator_spec.md` reviewed by S3 and S4
- [ ] Questions in section 8 of the spec answered
- [ ] Messages in sections 6 and 7 sent
- [ ] Domain expert named
- [ ] NIN permission email sent (for the food list) and NFHS request submitted
