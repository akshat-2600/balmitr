# Week 7 – Food Suggestions (Student 5)

## 1. What is built
`suggest_foods(child)` gives simple food ideas for each meal slot: **staple, protein, vegetable, fruit, energy boost**.
It uses rules, not machine learning. It takes into account the child's age, diet, season, price, allergies and growth status.

## 2. Why there are no nutrient numbers yet
| Reason | What it means |
|---|---|
| IFCT 2017 use was not authorized | The user reported NIN-IFCT's 4 December 2026 reply: permission for product use or storage is currently unavailable. Do not import, reproduce, or ship IFCT data under this request. |
| The ICMR-NIN RDA numbers must come from the official table, not from websites | No "how much energy/protein is needed" calculation yet |

So the prototype works with **food groups and simple tags** (for example "protein_rich"). It does not calculate nutrient gaps or claim to meet RDA targets. A different nutrient source would need its own verified rights, provenance, suitability and domain review before use.
All tags, age limits, allergens, price bands and form notes in the starter list are **my starting suggestions** (`reviewed = false`). The domain expert must review them.

## 3. Files
| Path | What it is |
|---|---|
| `ml/balmitr_ml/reference_data/foods/foods_starter.csv` | 35 common foods with Hindi names |
| `ml/balmitr_ml/foods.py` | Loads and checks the food list |
| `ml/balmitr_ml/food.py` | `suggest_foods` and `child_from_assessment` |
| `ml/balmitr_ml/config/food_rules.json` | Meal slots, tags to prefer by status (placeholders) |
| `ml/tests/test_food.py`, `test_foods_file.py` | Tests |

## 4. The food list (CSV)
| Column | Meaning |
|---|---|
| `food_id`, `name_en`, `name_hi` | Unique id and names (Hindi to be checked by a native speaker) |
| `group` | `cereal_millet`, `pulse_legume`, `milk_dairy`, `egg`, `vegetable_green_leafy`, `vegetable_other`, `fruit`, `nuts_oilseed`, `fat_oil` |
| `diet` | `veg`, `egg` or `nonveg` |
| `min_age_months` | Do not suggest below this age |
| `season` | `all` or a list such as `summer` or `winter;monsoon` |
| `price_band` | `low`, `medium`, `high` (indicative; Student 4's admin can change it) |
| `tags` | `protein_rich`, `energy_dense`, `calcium_source`, `iron_source`, `vitamin_a_source`, `vitamin_c_source` |
| `allergens` | for example `milk`, `peanut`, `sesame`, `wheat`, `egg` |
| `form_note` | How to give it (for example "paste or powder only; never whole nuts") |
| `energy_kcal_100g` ... `vitamin_a_ug_100g` | Nutrient values. Leave empty until allowed |
| `nutrient_source` | **Required if any nutrient value is filled**, for example "IFCT 2017, table X, food code Y" |
| `reviewed` | `true` only after the domain expert approves that row |

Edit the file in VS Code, or in Excel with "Save as CSV UTF-8", or Hindi text will break. The tests refuse a nutrient number without a source.

## 5. How the foods are chosen
1. Under 6 months: no foods (`UNDER_6_MONTHS`). The breastfeeding message comes from the reviewed guidance content in Week 11.
2. Weight-for-height status SAM: no foods, `SAM_FOLLOW_PROTOCOL`. Management follows the government protocol.
3. Remove foods that are too young for the child, do not fit the diet, match an allergy or an excluded food, are out of season, or above the price limit.
4. Focus from status: underweight and acute (MAM) prefer `energy_dense` and `protein_rich`; stunted prefers `protein_rich` and `calcium_source`; overweight avoids `energy_dense`.
5. Score each food: +3 for each preferred tag, +2 low price (+1 medium), +1 if available all year. Ties are broken by food id.
6. `rotate` shifts the list so the worker sees different foods on different days.

## 6. Input and output
Input `child`: `age_months` (required) and optional `waz_status`, `haz_status`, `whz_status`, `overall`, `diet`, `season`, `max_price_band`, `exclude_allergens`, `exclude_food_ids`. Build it from an `assess_growth` result with `child_from_assessment(result, diet="veg", season="winter")`.

Output (shape):
```json
{
  "ok": true, "mode": "suggest", "focus": ["underweight"], "message_codes": [],
  "meal_pattern": ["staple", "protein", "vegetable", "fruit", "energy_boost"],
  "suggestions": {
    "protein": [{"food_id": "chana_dal", "name_en": "Chana dal", "name_hi": "चना दाल",
                 "reasons": ["Helps with protein", "Low cost"], "form_note": "Cook soft and mash",
                 "nutrients": null, "reviewed": false}]
  },
  "missing_slots": [], "all_reviewed": false, "rules_provisional": true
}
```
`mode` is `suggest`, `refer` (SAM) or `none` (under 6 months). Errors: `{"ok": false, "errors": [...]}`.

| Message code | Meaning |
|---|---|
| `UNDER_6_MONTHS` | No foods; show breastfeeding guidance |
| `SAM_FOLLOW_PROTOCOL` | Refer and follow the protocol; no app food list |
| `MAM_SUPPLEMENTARY_ONLY` | Suggestions only add to the protocol's care |
| `SEVERE_STATUS_REVIEW` | Severely underweight or stunted: health worker should review |

Note: in the Week 2 interface note I wrote that `suggest_foods` returns a list. It now returns the dictionary above.

## 7. For the domain expert
1. Review each row of `foods_starter.csv`: minimum age, allergens, tags, price band, form note. Set `reviewed` to `true` only for rows approved.
2. Review the placeholders in `food_rules.json`: preferred tags per status, the meal slots, the rule "SAM = refer".
3. Ask: are foods suggested for MAM children acceptable as extra advice?

## 8. IFCT permission
- The user supplied NIN-IFCT's response dated 4 December 2026, which states that permission for use or storage in products is not currently available. Keep IFCT values out of the repository, databases, packages and app. A later policy or separate explicit authorization would require a fresh review.
- The existing starter food-group list and rules are draft placeholders and require review by a qualified nutrition expert before any real-world use. The recommendation endpoint remains unavailable pending the backend data and safety contracts.

## 9. Messages to send
**To Student 4:**
> Hi S4, the food list is `ml/balmitr_ml/reference_data/foods/foods_starter.csv` (columns in docs/ml/10_week7_food_notes.md, section 4). Please build FoodItem with those columns plus an import command that reads this CSV (UTF-8). Tags and allergens are separate lists; `reviewed` must be stored.

**To Student 3:**
> Hi S3, please add `GET /children/{id}/food-suggestions?season=&diet=&max_price_band=` that builds the child from the latest assessment with `child_from_assessment` and returns `suggest_foods`. If `mode` is `refer` or `none`, return it as is.

**To Student 1:**
> Hi S1, for the food suggestion screen: show each slot with the foods' `name_hi` or `name_en`, `reasons` and `form_note`. If `mode` is `refer`, show "Refer as per protocol" instead of a list. If `all_reviewed` is false, show a small "draft" label.

## 10. Week 7 checklist
- [x] Email to NIN sent; user-provided refusal recorded (4 December 2026)
- [ ] `pytest` passes
- [ ] Domain expert reviewed the food list and rules
- [ ] Messages sent to S3, S4, S1
- [ ] Pull request opened
