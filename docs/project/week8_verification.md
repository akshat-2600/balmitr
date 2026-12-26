# Week 8 verification and research deployment

Status is pending execution. Use only synthetic records in the development app.

## Hindi and TalkBack

Set Hindi as the primary device language. Test the risk screens at 320, 360, 393
and 412 dp, at standard and enlarged text. Confirm wrapped filters, long names,
cached status, the date picker, error and empty states, and scrollable explanations.
Only the Week 8 risk strings have Hindi resources. Check the translations with a
Hindi speaker. Names stay in their original script.

On a device with TalkBack enabled, swipe through the dashboard, open a named child's
details, open the explanation sheet, dismiss it and return. Check that each button
has a clear purpose, headings are navigable, filter selection is announced, focus
returns sensibly and the weight direction is understandable without the arrow.
Record device, Android and TalkBack versions, locale, font size and failures.
The automated test exercises Compose semantics and a 320 dp Hindi layout at 1.5x.
It cannot establish what a screen reader actually speaks.

## Revocation

Run tests.test_risk_revocation in the growth Docker image. It uses Django's
temporary database and real loopback HTTP with one JWT. Both list and detail
must return 200, then 404 after removal, then 200 after reassignment.

For a separate physical-device check use a disposable AWW with one synthetic
centre. Keep a second authorized administrator session open. Record the original
test assignment, open the risk sheet on the phone, then remove only that test
assignment using the existing assignment controls. Keep the phone online.
On the next refresh or foreground poll, the sheet and child list must disappear.
In Database Inspector check that risk_assessments has no rows for that centre.
Do not clear app storage. Restore the assignment using the administrator and
sign in again. Confirm another account's data is unchanged. If disconnected,
a device cannot discover a server-side change until it reconnects.

## Independent validation

Freeze the rule version, measurement validity criteria, target population, review
protocol and acceptance criteria before comparing results. Use a separate authorized
case set and independent qualified reviewers blinded to app predictions. Record
reviewer qualifications, disagreements, adjudication and approval separately.
Use opaque case keys only. Two local CSVs must each have header
`case_key,level` with high, watch, low or unknown. From ml run

```powershell
.\.venv\Scripts\python.exe -m experiments.review_risk --reference "$env:REVIEW_CSV" --predictions "$env:RULE_OUTPUT_CSV"
```

The output is an agreement matrix with reference rows and prediction columns.
Review all missed high cases and abstentions. This comparison cannot grant clinical
approval or validate a future outcome forecast.

## Experimental forecast

The research endpoint is a lower recorded weight at the first subsequent visit
30–60 days later. This interval is a software experiment choice. It is not a
clinical standard. Use one eligible next visit per baseline and exclude invalid
measurements. Document missing follow-ups. Never infer a follow-up from NFHS.
Provide an authorized de-identified CSV outside Git with columns

```text
child_key,waz,haz,whz,weight_kg,next_weight_kg,days_to_next
```

Use a stable pseudonym per child. The three baseline z-scores are the only model
inputs. Both weights define the outcome and the interval sets eligibility.
The split holds out children. Retain ROC-AUC and Brier results, compare against
the constant baseline and obtain independent temporal and site validation,
calibration checks, subgroup evaluation and clinical review before any care use.

From ml with BALMITR_PAIRS set to the approved local CSV and a fresh output path

```powershell
$model = "E:\Balmitr\data\experiments\forecast-v1.json"
.\.venv\Scripts\python.exe -m experiments.train_visit_forecast --pairs "$env:BALMITR_PAIRS" --out "$model"
```

Keep the printed SHA-256 separately. With the existing synthetic Firebase Compose
environment loaded, run from backend after building the updated growth image

```powershell
$digest = Read-Host "SHA-256 from trusted export"
$centre = "94d4564e-34b0-486e-a2f3-e71c16664aa7"
docker compose -p balmitr-firebase-13b589a6 -f compose.yaml -f compose.firebase.example.yaml -f compose.growth.example.yaml run --rm --build --no-deps -v "${model}:/run/forecast.json:ro" web python manage.py evaluate_visit_forecast --centre $centre --sha256 $digest
```

This one-shot development job reports only scored and skipped counts. It neither
publishes predictions nor alters the database. A successful run establishes
input compatibility only. The NFHS household forest remains separate.
