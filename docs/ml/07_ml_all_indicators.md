# Week 5 – All Four Indicators (Student 5)

## 1. What is new
`assess_growth` version 0.3 now returns four z-scores and a weight-for-height status:
weight-for-age (WAZ), length/height-for-age (HAZ), weight-for-length/height (WHZ), BMI-for-age (BAZ).
Children above 5 years use the WHO 2007 reference (no WHZ for them).

## 2. Input (changed from Week 4)
| Field | Required? | Example |
|---|---|---|
| `sex` | Yes | `"F"` |
| `date_of_birth`, `measurement_date` | Yes | `"2025-01-01"` |
| `weight_kg` | Yes | number above 0 |
| `length_height_cm` | **Yes (new)** | number above 0, one decimal |
| `position` | **Yes (new)** | `"lying"` or `"standing"` |
| `oedema` | **Yes (new)** | `true` or `false` (swelling of both feet) |
| `muac_mm` | No | stored only, not used for status |

## 3. Output (shape; values are examples of the form, not real results)
```json
{
  "ok": true,
  "engine_version": "0.3.0",
  "reference_version": "WHO-2006-2007",
  "age_days": 365,
  "age_months": 12.0,
  "measurement": {"weight_kg": 9.0, "length_height_cm_entered": 80.0, "length_height_cm_used": 80.0,
                  "position": "lying", "adjustment_cm": 0.0, "bmi": 14.06, "oedema": false, "muac_mm": null},
  "indicators": {
    "waz": {"z": 0.0, "status": "normal", "reference": "who2006"},
    "haz": {"z": 0.0, "status": "normal", "reference": "who2006"},
    "whz": {"z": 0.0, "status": "normal", "reference": "who2006", "table": "wfl"},
    "baz": {"z": 0.0, "status": "info", "reference": "who2006"}
  },
  "warnings": [{"indicator": "whz", "code": "OEDEMA_PRESENT", "message": "..."}],
  "overall": "normal"
}
```
Errors: `{"ok": false, "errors": [{"field", "code", "message"}]}` with `MISSING_FIELD`, `INVALID_VALUE`, `BEFORE_BIRTH`, `FUTURE_DATE`, `AGE_OUT_OF_RANGE`.
Warning codes: `IMPLAUSIBLE_VALUE`, `OUT_OF_RANGE`, `LENGTH_HEIGHT_ADJUSTED`, `OEDEMA_PRESENT`, `WHZ_NOT_AVAILABLE`.

## 4. Decisions I made (tell your guide / domain expert)
| # | Decision | Why |
|---|---|---|
| 1 | Under 731 days use weight-for-length (wfl); from 731 days use weight-for-height (wfh) | WHO uses length before 24 months and height after |
| 2 | Measured standing under 24 months: add 0.7 cm. Measured lying at 24 months or more: subtract 0.7 cm | WHO adjustment between length and height |
| 3 | Oedema = SAM only up to 5 years (1856 days). Above that it is only a warning | The SAM definition is for under 5s; ages 5 to 6 are an open question (O2) |
| 4 | `overall` = the weight-for-height status (SAM, MAM, normal, overweight, obese) or `null` | Same as spec 04 |
| 5 | BMI uses the adjusted length/height; BAZ status is `"info"` | Spec 04 says informational only |
| 6 | Above 5 years the table key is completed months = whole number of (days / 30.4375) | WHO 2007 tables are by month |
| 7 | Length/height is rounded to 0.1 cm for table lookup; the app should only allow one decimal | WHO weight-for-length tables go in 0.1 cm steps |
| 8 | MUAC is stored but not used | Government protocol does not use it for SAM screening (O3) |

## 5. Things to confirm against WHO (do not skip)
| # | What to confirm | Where |
|---|---|---|
| 1 | The 0.7 cm adjustment and that the switch is at 731 days (24 months) | WHO "Instructions" PDF and WHO Anthro software |
| 2 | BMI is calculated with the adjusted length/height | WHO Anthro software |
| 3 | How WHO 2007 looks up age (completed months?) and whether it adjusts z beyond ±3 for weight and BMI | `computation.pdf` for the 2007 reference (link in SOURCES.md) |
| 4 | Whether WHO software rounds or interpolates length/height | Test cases with 2 decimals |
| 5 | Weight-for-age warning limits (-6 / +5) | WHO Anthro |

If a WHO software result differs from ours by more than 0.01, find which of these causes it and fix the code (the fix is usually one line in `growth.py` or `thresholds.json`).

## 6. Check 1 – WHO's own numbers for all 16 files
```bash
cd ml
python scripts/check_against_who_sd_columns.py ~/Downloads/wfa-boys-zscore-expanded-tables.xlsx
```
Run it for every WHO Excel file you downloaded. Pass = `Over tolerance: 0`.

## 7. Check 2 – WHO software cases (at least 15)
Put them in `ml/tests/who_cases_all_indicators.csv` (only numbers from the WHO software). Include:
- ages near the table switches: 730 and 731 days, 1856 and 1857 days
- standing under 24 months and lying at 24 months or more
- one child with oedema, one very low weight (z below -3), one very high weight (z above +3)
- a boy and a girl for each age group; two children aged 5 to 6 years (WAZ, HAZ, BAZ only)
Run `pytest`. A case passes if every z-score is within 0.01.

## 8. Words for the app (for Student 1; Hindi to be done with the team)
| Code | Suggested text |
|---|---|
| `normal` | Normal |
| `moderately_underweight` | Underweight |
| `severely_underweight` | Severely underweight |
| `stunted` | Short for age (stunted) |
| `severely_stunted` | Very short for age (severely stunted) |
| `MAM` | Moderate acute malnutrition |
| `SAM` | Severe acute malnutrition: refer as per protocol |
| `overweight` / `obese` | Overweight / Obese |
| `info` | Shown for information only |

## 9. Week 5 checklist
- [ ] All 16 WHO CSV tables converted and listed in `SOURCES.md`
- [ ] `pytest` passes with no skipped table tests
- [ ] Check 1 passes for all WHO files
- [ ] At least 15 WHO software cases pass
- [ ] Section 5 items confirmed (write the result next to each)
- [ ] Messages sent to S3, S4, S1, S2
- [ ] Pull request opened
