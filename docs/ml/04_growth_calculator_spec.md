# BalMitr – Growth Calculator Spec (Week 2, Student 5)

## 1. What it does
Takes a child's details and one measurement, and returns WHO-based z-scores, a status for each indicator, warnings, and a risk level with reasons.
It is rule-based (WHO tables and formulas). It is **not** machine learning.

## 2. Inputs

| Field | Required? | Example | Note |
|---|---|---|---|
| `sex` | Yes | `"F"` or `"M"` | |
| `date_of_birth` | Yes | `"2024-03-10"` | |
| `measurement_date` | Yes | `"2026-11-02"` | Must not be before birth date or in the future |
| `weight_kg` | Yes | `10.4` | |
| `length_height_cm` | Yes | `82.0` | |
| `position` | Yes | `"lying"` or `"standing"` | Lying is normal under 24 months, standing from 24 months |
| `oedema` | Yes | `true` / `false` | Swelling of both feet. Needed to find SAM |
| `muac_mm` | No | `135` | Stored and shown only. Not used for status |

## 3. Which WHO tables are used

| Child age | Indicators we calculate |
|---|---|
| 0 to 59 months | Weight-for-age (WAZ), length/height-for-age (HAZ), weight-for-length/height (WHZ), BMI-for-age (BAZ) using WHO 2006 standards |
| 60 to 72 months | WAZ, HAZ, BAZ using WHO 2007 reference. **No WHZ** (WHO has no weight-for-height table for this age) |

For 60–72 months, SAM/MAM cannot be found from WHZ. Our proposal: show WAZ/HAZ/BAZ status only and mark "check with health worker". This needs the domain expert's OK (see section 8).

## 4. How the z-score is calculated
WHO LMS method. For each child, find L, M, S from the WHO table (by sex and age, or by length/height for WHZ), then:

- If L is not 0: `z = ((value / M) ** L − 1) / (L × S)`
- If L is 0: `z = ln(value / M) / S`

For **weight-based indicators only** (WAZ, WHZ, BAZ), when z is beyond ±3, WHO adjusts it:
- `SD3pos = M(1 + 3LS)^(1/L)`, `SD23pos = SD3pos − M(1 + 2LS)^(1/L)`
- `SD3neg = M(1 − 3LS)^(1/L)`, `SD23neg = M(1 − 2LS)^(1/L) − SD3neg`
- If z > 3: `z = 3 + (value − SD3pos) / SD23pos`
- If z < −3: `z = −3 + (value − SD3neg) / SD23neg`

Height-for-age (HAZ) is **not** adjusted.

Before using it, confirm the formula once in the WHO "Methods and Development" book, then check results against the WHO software (Week 4).

**Age:** count days from birth date to measurement date, then convert to months as the WHO table needs.
**Lying vs standing:** if a child under 24 months was measured standing, or a child 24 months or older was measured lying, apply the WHO length/height adjustment (about 0.7 cm — confirm in the WHO document).

## 5. Status labels

| Indicator | Z-score | Label |
|---|---|---|
| WAZ | −2 or higher | `normal` |
| | −3 up to below −2 | `moderately_underweight` (MUW) |
| | below −3 | `severely_underweight` (SUW) |
| HAZ | −2 or higher | `normal` |
| | −3 up to below −2 | `stunted` |
| | below −3 | `severely_stunted` |
| WHZ | −2 or higher | `normal` |
| | −3 up to below −2 | `MAM` |
| | below −3, **or oedema = true** | `SAM` |
| | above +2 | `overweight` |
| | above +3 | `obese` |
| BAZ | same style as WHZ, informational only | |

The cut-offs are put in one config file (`ml/config/thresholds.json`), not hard-coded in many places.

## 6. Warnings (possible typing mistakes)

| Indicator | Flag when z is |
|---|---|
| HAZ | below −6 or above +6 |
| WAZ | below −6 or above +5 |
| WHZ | below −5 or above +5 |
| BAZ | below −5 or above +5 |

(One source gives different WAZ limits. We confirm against the WHO software in Week 4.)
Other warnings: weight or height is zero or negative, height lower than at the last visit, measurement date before birth date, age above 72 months, length/height outside the WHO table range (then WHZ is `out_of_range`).

## 7. Outputs

```json
{
  "engine_version": "0.1.0",
  "reference_version": "WHO-2006-2007",
  "age_days": 603,
  "age_months": 19.8,
  "indicators": {
    "waz": {"z": -2.4, "status": "moderately_underweight"},
    "haz": {"z": -1.1, "status": "normal"},
    "whz": {"z": -2.6, "status": "MAM"},
    "baz": {"z": -2.5, "status": "info"}
  },
  "warnings": [],
  "overall": "MAM",
  "risk": {"level": "watch", "method": "rules", "reasons": ["Weight is low for height"]}
}
```
(The numbers above are only an example of the shape, not a real calculation.)

- `overall` = the most serious acute status: SAM, then MAM, then `normal`.
- `risk` is added in Week 8. Until then it is `null`.

## 8. Decisions to agree this week

| # | Question | Proposal | Who decides |
|---|---|---|---|
| 1 | Children 60–72 months | Show WAZ/HAZ/BAZ only, no SAM/MAM | S5 + domain expert |
| 2 | MUAC | Optional field, shown but not used for status (the government protocol does not use it for SAM screening) | Team |
| 3 | Oedema field | Required, yes/no | S4 adds it |
| 4 | Who is the domain expert? | A faculty member or a nutritionist | Team |
| 5 | Risk level names | `low`, `watch`, `high` | S1 + S4 |

## 9. Test plan (for Weeks 4–6)
- Test cases come from the WHO tables and the WHO software, never invented.
- Cover: boys and girls, birth day, exactly 24 months, 59 and 60 months, values beyond ±3, warning cases.
- A test passes if our z-score matches the WHO software within 0.01.
- Fake data is used only to test the API and app, and is labelled "synthetic".
