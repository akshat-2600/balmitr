# Week 2 growth and ML interface reconciliation

Status: design and implementation inventory for S3/S4/S2 review; not a clinical sign-off or a promise that uncommitted work will be merged. This supplements [growth specification](04_growth_calculator_spec.md) and [interface specification](05_ml_interface.md), whose illustrative examples predate the current code. No Django integration exists yet.

## Growth inputs and validation boundary

Backend services pass `assess_growth(data)` a dictionary containing `sex` (current loader accepts M/F and recognised male/female aliases), `date_of_birth` and `measurement_date` (dates or ISO date strings), `weight_kg`, `length_height_cm`, `position` (`lying`/`standing`), and `oedema` (boolean). Optional `muac_mm` is recorded but is not used in the current classification. Weight, length/height and MUAC are kg, cm and mm respectively. The backend should validate types, finite positive measurements, consent and centre scope before calling the package; it owns persistence and safe API error mapping.

The current calculator rejects missing fields, invalid dates, future measurements, dates before birth and age over the configured 72-month limit. It adjusts length/height for position, looks up age/sex reference rows, and flags implausible or unavailable indicator values. Exact age boundaries, adjustment, cut-offs, MUAC and oedema handling require domain review; null indicators and warnings are not a normal classification. Extreme or malformed data and unavailable reference files may raise exceptions, so callers must not rely on the earlier document's universal no-crash promise. Tests and clinical validation are separate obligations.

## Existing function contracts

| Function | Input | Current output / limitation |
|---|---|---|
| `assess_growth(data, data_dir=None, today=None)` | Measurement dictionary; last two arguments are test hooks. | Success: `ok`, `engine_version`, `reference_version`, ages, `measurement`, `indicators` (`waz`, `haz`, `whz`, `baz` with `z`, `status`, `reference`; WHZ also `table`), `warnings`, `overall`. Failure normally contains `ok: false` and `errors`. It does **not** return a `risk` field. |
| `trend(history, rules=None)` | Dated visit dictionaries; helper `history_item_from_assessment` converts successful growth results. | Returns visit comparison, flags and provisional status; fewer than two visits return a note. Not a prediction. |
| `suggest_foods(child, foods=None, rules=None, top_n=3, rotate=0, reviewed_only=False)` | Age, optional statuses and dietary constraints; `child_from_assessment` builds the basic input. | Returns a **dictionary**, not the list stated in the older interface: `ok`, `mode`, `suggestions`, `focus`, `message_codes`, `missing_slots`, `rules_provisional` and review status. Rules/food rows are provisional. |
| `assess_risk(assessment, trend=None, follow_up=None, rules=None)` | Successful growth result, optional trend and follow-up. | Separate rule-based `level`, reasons, actions, `method`, `rules_version` and provisional flag. This file and its export are currently uncommitted workspace work, not an established committed release. |

Risk and food results do not automatically contain the growth engine/reference versions. The backend must associate them with the stored assessment and record actual rule/model versions where available; do not invent version fields or silently substitute unavailable rules. Existing package metadata says `0.1.0`, while the working tree engine version says `0.6.0`; resolve the release/version policy before integration.

## Risk feature inventory for this project

| Candidate input | Source in current/project design | State |
|---|---|---|
| WAZ/HAZ/WHZ status, plausibility warnings, oedema | Growth assessment from child DOB/sex and measurement | Existing deterministic calculations; provisional thresholds need expert review. |
| Weight change, no gain, status changes | Prior measurement/assessment history | Existing trend rules, provisional; needs S4 persisted history and S3 service integration. |
| Overdue follow-up, appetite test, medical complication | Proposed follow-up workflow | Optional in uncommitted risk code; not yet collected by any implemented backend. Do not infer missing values. |
| Food preferences, allergy exclusions, season, price | Optional food-suggestion input | No implemented app collection or approved server fields; not evidence of a nutrient gap. |

Do not use NFHS-only illness, household or breastfeeding features as app inference inputs unless S3/S4 establish legitimate collection, permissions, schema and validation. Cross-sectional experimental models assess associations with current status, not future deterioration. Rule-based risk is the fallback; no trained model is approved for deployment.

## Tooling baseline and decisions

The current `ml/pyproject.toml` declares Python >=3.10 and pytest configuration; the existing GitHub ML workflow runs Python 3.11 and pytest. Adopt Python 3.11 as the shared CI baseline while retaining the declared >=3.10 compatibility until tested and intentionally changed. pytest remains the test runner. No lint tool is currently configured; propose Ruff for a future reviewed tooling PR, with pinned version and selected rules agreed by the team, rather than claiming lint currently runs or changing dependencies in this specification task.

## Reconciliation checklist

- S4: ensure assessment JSON, measurement, DOB/sex and engine/reference version persistence match the actual output; align local/server identifiers with S2.
- S3: use a backend service, enforce scoped permissions, translate validation errors safely, and handle unexpected exceptions without exposing child data. Do not call an uncommitted risk module as a released dependency.
- S2/S1: distinguish pending, missing, unavailable, provisional and server-confirmed results; avoid diagnosis language.
- S5/domain reviewer: independently validate WHO examples, thresholds, age boundaries, diet/allergen safety and risk actions. Confirm an actual version/release policy and approved interface before API freeze.
