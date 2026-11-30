# BalMitr – Growth Calculator Validation Report (Student 5)

Version: ____   Date: ____   Engine version: ____ (`balmitr_ml.__version__`)

## 1. What was checked
| # | Check | How | Result |
|---|---|---|---|
| 1 | Our maths against WHO's published SD columns (all WHO Excel files) | `scripts/check_against_who_sd_columns.py` | Files checked: __ of 16. Files with mismatches: __ |
| 2 | Our z-scores against WHO Anthro software | `tests/who_reference_cases.csv` and `tests/who_cases_all_indicators.csv` | Cases: __. Matching within 0.01: __ |
| 3 | Automated tests | `pytest` in `ml/` | Passed: __. Failed: __. Skipped: __ |
| 4 | Age and cut-off edge cases | Tests in `test_age.py`, `test_config.py` | Passed / Failed |
| 5 | Trend rules | `tests/test_trend.py` | Passed / Failed |

## 2. WHO software cases
| # | Sex | Age (days) | Weight kg | Height cm | Position | Oedema | Indicator | WHO software | Ours | Difference |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | | | | | | | | | | |
| 2 | | | | | | | | | | |
| 3 | | | | | | | | | | |

(Add rows. Include ages 730/731 days, 1856/1857 days, standing under 24 months, lying from 24 months, oedema, very low and very high weight.)

## 3. Problems found and what was done
| Problem | Cause | Fix | Date |
|---|---|---|---|
| | | | |

## 4. Review sheet for the domain expert
Please tick each item that is correct, or write the change.

| # | Rule used by the calculator | OK? | Comment |
|---|---|---|---|
| 1 | Underweight: weight-for-age z below -2. Severe: below -3 | ☐ | |
| 2 | Stunted: height-for-age z below -2. Severe: below -3 | ☐ | |
| 3 | Weight-for-height: MAM from -3 to below -2, SAM below -3, overweight above +2, obese above +3 | ☐ | |
| 4 | Swelling of both feet = SAM (children up to 5 years) | ☐ | |
| 5 | Children over 5 years: no weight-for-height or SAM/MAM, only weight-for-age, height-for-age and BMI-for-age | ☐ | |
| 6 | MUAC is recorded but not used to decide status | ☐ | |
| 7 | Typing-mistake warnings: height-for-age beyond ±6, weight-for-age below -6 or above +5, weight-for-height and BMI-for-age beyond ±5 | ☐ | |
| 8 | Length measured lying under 24 months, height standing from 24 months (0.7 cm adjustment if measured the other way) | ☐ | |
| 9 | Trend: minimum days between visits (placeholder 14) | ☐ | |
| 10 | Trend: height decrease tolerance (placeholder 0.5 cm) | ☐ | |
| 11 | Trend: number of visits without gain for the alert (placeholder 2) | ☐ | |
| 12 | Status worsened = moved to a worse undernutrition category since the last visit | ☐ | |

## 5. Sign-off
| | Name | Role | Date | Signature |
|---|---|---|---|---|
| Student 5 | | ML/AI | | |
| Domain reviewer | | | | |
| Project guide | | | | |

Open points after review: ____________________________________________
