# Week 8 – Risk Level and NFHS Checks (Student 5)

## 1. Download from DHS (your account is authorized)
You are authorized for **Survey** datasets. You need **one data file and two documents**.

| What | Needed? | Why |
|---|---|---|
| **India: Standard DHS, 2019-21 (NFHS-5), Children's Recode (KR), Stata (.dta)** | **Yes** | Child weight, height and WHO z-scores; used for the engine check and the model experiment |
| DHS-7 **Recode Manual** (PDF, link in your approval email) | Yes | Explains every variable name and code |
| **Guide to DHS Statistics** (PDF, same email) | Yes | How DHS calculates indicators |
| Word file with India-specific notes | Optional | Per your email it is inside the Individual (IR) and Male recode zips. Check the KR zip first. Only if it is missing, download the IR zip, read the Word file, and do not use the IR data |
| Household, Women, Birth, Men, Couples, GPS, HIV/biomarker files | **No** | Not needed, and GPS or biomarker files need a separate request |

Steps:
1. Log in at the DHS Program login page (link in your email).
2. Open **Your Project** and go to the download page for your authorized datasets.
3. Choose **India**, then the survey **India: Standard DHS, 2019-21**.
4. Under **Children's Recode (KR)** choose the **Stata dataset (.dta)** download.
5. Save the zip **outside the repository**, for example `E:\Balmitr\data\dhs\`. Unzip it. You get a file like `IAKR….DTA` (the exact name does not matter).
6. Download the Recode Manual and the Guide to DHS Statistics from the links in your email.

Rules from your authorization letter:
- Never put the data in GitHub, never send it to teammates or any tool/dashboard. Only co-researchers registered on your project may receive the downloaded files; everybody else must register and apply themselves.
- Use it only for the project you registered (checking the growth calculator and a basic screening model).
- Send a PDF of any report that uses the data to **references@dhsprogram.com**.
- Reports with totals only (our reports) are fine. Do not publish rows of children.
- If you are unsure whether a trained model file may be shared, ask archive@dhsprogram.com. By default, do not commit model files.
- Add these lines to the repo's `.gitignore`: `ml/data/`, `*.dta`, `*.DTA`, `*.zip`.

## 2. New: rule-based risk level
`assess_risk(assessment, trend=None, follow_up=None)` returns a risk level and reasons. It follows simple rules and works with no training data. Treat it as the product's risk level.

| Level | When (all placeholders for the domain expert) |
|---|---|
| **high** | SAM (including swelling of both feet), MAM, severely underweight, severely stunted |
| **watch** | Moderately underweight, stunted, overweight or obese, weight loss, weight unchanged, no gain at several visits, status worse than last visit, overdue follow-up |
| **low** | None of the above |
| **unknown** | No valid indicator at all |

Details:
- An indicator flagged as a typing mistake is ignored, and the result says `check_measurement: true` with action `REMEASURE`.
- `priority_score` sorts children within the list (SAM highest). Weights are in `config/risk_rules.json`.
- For SAM, actions follow the protocol structure I read in the NITI Aayog report: complication or failed appetite test gives `REFER_NRC`; both fine gives `COMMUNITY_MANAGEMENT_SAM`; anything missing gives `DO_APPETITE_TEST_AND_MEDICAL_CHECK`. Confirm against the MWCD protocol (open item O9).
- Inputs for `follow_up`: `appetite_test` (`pass`/`fail`/`not_done`), `medical_complication` (true/false/none), `overdue_follow_up` (true/false).

Output (shape):
```json
{"ok": true, "method": "rules", "rules_version": "0.1.0-provisional", "rules_provisional": true,
 "level": "high", "priority_score": 100,
 "reasons": [{"code": "SAM", "text": "Severe acute malnutrition: refer as per protocol"}],
 "recommended_actions": ["DO_APPETITE_TEST_AND_MEDICAL_CHECK"], "check_measurement": false}
```

Questions for the domain expert:
1. Is MAM "high" or "watch"?
2. Are severely underweight and severely stunted "high"?
3. Should overweight or obese children appear in the "watch" list?
4. Are the SAM actions right for Anganwadi workers?

Suggested app words for the action codes (Student 1; to be confirmed with the protocol):
| Code | Text |
|---|---|
| `REFER_NRC` | Refer to the Nutrition Rehabilitation Centre / health facility as per protocol |
| `COMMUNITY_MANAGEMENT_SAM` | Manage in the community and follow up as per protocol |
| `COMMUNITY_MANAGEMENT_MAM` | Give care and follow up as per protocol |
| `DO_APPETITE_TEST_AND_MEDICAL_CHECK` | Do the appetite test and ask the ANM for a medical check |
| `HEALTH_WORKER_REVIEW` | Ask the health worker to review this child |
| `REMEASURE` | Measure again |

## 3. NFHS check 1 – is our calculator right on real data?
DHS gives its own WHO z-scores for the same children. `validate_engine` compares ours with theirs.
```bash
cd E:\Balmitr\balmitr\ml
pip install -r requirements-experiments.txt
python -m experiments.nfhs.inspect_kr --kr "E:\Balmitr\data\dhs\IAKR....DTA"
python -m experiments.nfhs.validate_engine --kr "E:\Balmitr\data\dhs\IAKR....DTA" --out ..\docs\ml\13_engine_vs_nfhs.md --limit 20000
```
Run `inspect_kr` first. Compare the variable labels and codes it prints with the Recode Manual. If a code differs from what I assumed (listed in `experiments/nfhs/dhs_vars.py`), change it there and tell me. Then run without `--limit` for the final report.
Expect small differences because DHS only gives age in whole months. Large differences for one indicator mean a method problem (age, lying vs standing, table range): send me the report.

## 4. NFHS check 2 – small screening-model experiment (optional)
```bash
python -m experiments.nfhs.train_screening_model --kr "E:\Balmitr\data\dhs\IAKR....DTA" --target wasted --out ..\docs\ml\12_screening_model_report.md --limit 50000
```
Run again without `--limit`, and for `--target stunted` and `underweight` (use a different `--out`). The report compares age + sex alone with models that add child factors and household factors, with 95% intervals. It also prints a suggested decision.
- Honest limits: NFHS is a one-time survey, so this finds associations with **current** status, not who will worsen. BalMitr already measures weight and height, so the WHO rules beat any such model for a measured child.
- **Decision rule I suggest:** a richer model is worth mentioning as promising only if its AUC interval is clearly above the age + sex baseline. Even then, do not put it in the app unless the team collects the extra fields (illness, breastfeeding, size at birth). Otherwise write "no model was added; the rule-based risk is used".
- In the project report, state the real numbers from the generated files. Never quote numbers you did not generate.

## 5. Messages to send
**To Student 3:**
> Hi S3, `assess_risk(assessment, trend, follow_up)` is in the PR. Please call it after `assess_growth` and `trend` and return it in the API. `follow_up` optional keys: `appetite_test` (pass/fail/not_done), `medical_complication`, `overdue_follow_up`. Details in docs/ml/11_week8_risk_notes.md.

**To Student 4:**
> Hi S4, please store per assessment: `risk_level`, `priority_score`, `risk_reasons` (JSON), `recommended_actions` (JSON), `check_measurement`, `risk_method`, `rules_version`. For the "children needing attention" list sort by level (high, watch, low) then `priority_score` descending. We also need the follow-up fields: `appetite_test`, `medical_complication`, `overdue_follow_up`.

**To Student 1:**
> Hi S1, risk card: show `level` (high, watch, low, unknown), the `reasons[].text`, and the action text (table in docs/ml/11_week8_risk_notes.md). If `rules_provisional` is true show a small "draft" label. Do not use the word "diagnosis". If `check_measurement` is true show "Please measure again".

## 6. Week 8 checklist
- [ ] KR file downloaded and unzipped outside the repo; Recode Manual and Guide to DHS Statistics saved
- [ ] `inspect_kr` run; codes checked against the Recode Manual
- [ ] `validate_engine` report generated
- [ ] Screening experiment run (at least for `wasted`) and the report read honestly
- [ ] Domain expert answered the four questions in section 2
- [ ] Messages sent to S1, S3, S4
- [ ] `pytest` passes; pull request opened
- [ ] `.gitignore` updated so no data file can be committed
