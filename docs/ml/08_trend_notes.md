# Week 6 – Growth Trend (Student 5)

## 1. What is new
`trend(history)` compares the latest visit with the one before it and tells the app if the child is gaining, static or losing weight. It follows simple written rules (no machine learning).
Rule values live in `ml/balmitr_ml/config/trend_rules.json` and are **placeholders** until the domain expert confirms them.

## 2. How the backend uses it (for Student 3)
```python
from balmitr_ml import assess_growth, trend, history_item_from_assessment

def assess_and_trend(new_data, previous_visits):
    """previous_visits: saved assess_growth results with their measurement dates."""
    result = assess_growth(new_data)
    if not result["ok"]:
        return {"assessment": result, "trend": None}
    history = [history_item_from_assessment(saved["result"], saved["measurement_date"])
               for saved in previous_visits]
    history.append(history_item_from_assessment(result, new_data["measurement_date"]))
    return {"assessment": result, "trend": trend(history)}
```
Example only. Student 3 puts it in the service layer. Student 4 only needs to return the child's earlier visits (date and saved result).

## 3. Input
A list with one item per visit, in any order. Each item needs `measurement_date` and `weight_kg`.
Optional: `length_height_cm`, `waz`, `haz`, `whz` (z-scores) and `waz_status`, `haz_status`, `whz_status`.
`history_item_from_assessment(result, date)` builds an item from an `assess_growth` result.

## 4. Output
| Field | Meaning |
|---|---|
| `ok`, `visits_used` | `false` with `errors` if a date or weight is bad or two visits share a date |
| `days_between` | Days between the last two visits |
| `weight_change_kg`, `height_change_cm` | Latest minus previous (`null` if height is missing) |
| `z_change` | Change in `waz`, `haz`, `whz` (`null` if missing) |
| `status_change` | `improved`, `same`, `worsened` or `not_compared` for each indicator |
| `consecutive_weight_not_increased` | How many of the latest visit gaps in a row had no weight gain |
| `flags` | List of `{code, indicator, message}` |
| `rules_provisional` | `true` while the rule values are placeholders |

With fewer than 2 visits the result is `ok: true`, `flags: []` and a short note.

## 5. Flags
| Code | When it is raised |
|---|---|
| `WEIGHT_LOSS` | Weight is lower than at the previous visit |
| `WEIGHT_UNCHANGED` | Weight is exactly the same |
| `HEIGHT_LOWER_THAN_BEFORE` | Height is lower by more than the tolerance (a measuring mistake is likely) |
| `WAZ_WORSENED`, `HAZ_WORSENED`, `WHZ_WORSENED` | Status moved to a worse undernutrition category (for example normal to moderately underweight) |
| `GROWTH_FALTERING_SUSPECTED` | No weight gain at several visits in a row |
| `INTERVAL_TOO_SHORT` | Visits are too close together, so nothing else is judged |

Overweight and obese statuses are not counted as "worse" here.

## 6. Placeholder values (ask the domain expert)
| Setting | Placeholder | Question for the expert |
|---|---|---|
| `min_days_between_visits` | 14 | How close can two visits be before weight changes mean nothing? |
| `height_decrease_tolerance_cm` | 0.5 | How much height difference is normal measuring error? |
| `faltering_consecutive_visits` | 2 | How many visits without gain should raise the alert? |

If the expert gives different values, change only `trend_rules.json` and set `"provisional": false`.

## 7. Messages to send
**To Student 3:**
> Hi S3, `trend(history)` and `history_item_from_assessment()` are in the PR. Please call them after `assess_growth` when a measurement is saved (example in docs/ml/08_week6_trend_notes.md) and return `trend` in the API response.

**To Student 4:**
> Hi S4, to use the trend we need, for each child, the earlier visits: measurement date and the full saved `assess_growth` result (JSON). Please add an API/query that returns the last 5 visits in date order, and keep "two visits on the same date" blocked.

**To Student 1:**
> Hi S1, flags to show on the child profile: `WEIGHT_LOSS`, `WEIGHT_UNCHANGED`, `GROWTH_FALTERING_SUSPECTED`, `*_WORSENED`. Use each flag's `message` as the text. `rules_provisional: true` means the values are not yet approved, so avoid saying "diagnosis".

## 8. Week 6 checklist
- [ ] `pytest` passes
- [ ] Domain expert met; placeholders in section 6 answered
- [ ] `09_validation_report.md` filled in and signed
- [ ] Messages sent to S1, S3 and S4
- [ ] Pull request opened
