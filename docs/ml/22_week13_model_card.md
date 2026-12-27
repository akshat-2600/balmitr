# BalMitr model card · Week 13

## Decision support in the development app

The installed package and growth engine share version 0.6.0 from balmitr_ml/_version.py. The reference identifier is WHO-2006-2007. Risk rules have a separate version, 0.1.0-provisional. These rules were authored locally. Limit use to synthetic workflow testing until independent review.

The growth engine consumes sex, birth and measurement dates, weight, length or height, posture, oedema and applicable MUAC inputs. It reads packaged reference tables and returns indicator values, statuses, warnings and provenance. The risk service examines the current chronological history and assigns a provisional priority and reasons. Missing or invalid history yields unknown. A changed measurement invalidates its prior assessment. Package, reference version, rules, trend configuration and input history participate in the risk cache key.

If the optional comparison artifact is missing, invalid or times out, the existing rules remain authoritative. If required growth or risk code cannot run, the endpoint reports unavailability. No low-priority result is substituted. Monitoring records method, version, comparison state and elapsed milliseconds without patient identifiers. Review failures, latency changes and unexpected unknown results before rollout.

## Separate research experiment

The NFHS-5 forest nfhs5-stunted-household-rf-v1 estimates concurrent stunting status from survey features. It uses an India KR survey file held outside Git, with a group split by survey cluster and seed 42. The development log reported 154,436 training records and holdout ROC-AUC 0.634892. The earlier SHAP sample contained 128 holdout records. These figures describe the research experiment only. There is no clinical accuracy estimate for the app rules. A cross-sectional target cannot validate future deterioration.

Inputs include age, recorded sex, birth order and size, breastfeeding, recent illness indicators, residence, maternal education and household wealth. Several are unavailable in the app and may encode disadvantage or selection bias. The forest is incompatible with the three-score shadow interface. Do not deploy it or use household characteristics to deny services.

## Reproducible checks

From ml, run the following with an authorised local dataset. Omit --kr for synthetic timing alone.

```powershell
.\.venv\Scripts\python.exe -u -m experiments.integration_checks --iterations 200 --kr "E:\Balmitr\data\dhs\IAKR7EFL.DTA"
```

Record host, package versions, sample counts, median and nearest-rank p95 for warm single-visit growth plus rules. Survey batch prediction time excludes fitting. The optional forest check reports unweighted ROC-AUC and Brier score for recorded sex, age bands and urban/rural residence. It omits groups below 100 observations or 20 cases of either class. These descriptive comparisons do not establish fairness or external validity. Preserve the raw file, fitted objects and individual predictions outside Git.

## Week 13 local evaluation

The developer supplied two Windows runs of 200 warm iterations using package 0.6.0 and rules 0.1.0-provisional. Median and p95 were 0.0457 and 0.0653 ms on the first run, then 0.0456 and 0.0602 ms on the second. These timings cover a single synthetic input in Python. They exclude network, database and Android latency. Hardware details were not captured.

The research forest took 3,857.5869 ms to predict the 51,589-record holdout batch. Each grouping below partitions the same holdout.

| Group | Records | ROC-AUC | Brier score |
| --- | ---: | ---: | ---: |
| Male | 26,562 | 0.6267 | 0.2213 |
| Female | 25,027 | 0.6422 | 0.2123 |
| Urban | 10,345 | 0.6114 | 0.2011 |
| Rural | 41,244 | 0.6333 | 0.2209 |
| 0–11 months | 9,794 | 0.5723 | 0.1838 |
| 12–23 months | 10,036 | 0.6131 | 0.2304 |
| 24–59 months | 31,759 | 0.6286 | 0.2228 |

Discrimination was weakest at ages 0–11 months. The run includes no confidence intervals for subgroup differences. Keep the forest restricted to offline research.

## Recommendation review

Use the existing reviewed-rule and reviewed-food gates. For each candidate release, record rule version, source, food and recipe revisions, household portions, allergy exclusions, language, age range, reviewer name, review date, decision and unresolved issues. Verify stale assessment, inadequate consent and missing review cases return unavailable. Synthetic classroom fixtures cannot serve as approval records. Independent review and production authorisation remain open.
