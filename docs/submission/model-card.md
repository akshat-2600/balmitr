# ML report and model card | BalMitr 1.0.0

## Intended use

The college build demonstrates measurement processing and follow-up prioritisation with fictional records. It cannot diagnose a child, predict deterioration, establish nutritional adequacy or allocate services. A worker must be able to see why a priority appears and when information is missing.

## Components shipped and studied

| Component | Inputs and method | Output and safeguards |
|---|---|---|
| Growth package 0.6.0 | Sex, dates, weight, length or height, posture and applicable oedema and MUAC inputs. Packaged WHO-2006-2007 references. | Indicator scores, warnings and provenance. Android uses local LMS tables for provisional results. Reconcile after sync. |
| Priority rules 0.1.0-provisional | Valid chronological visit history, growth flags and trend rules | Priority level and reasons. Insufficient usable history can yield unknown. A single visit cannot establish direction. |
| Recommender 0.2 | Eligibility, consent, review metadata, age, allergies, exclusions and diet preferences | Only eligible reviewed material may be offered. Missing prerequisites should produce an unavailable state. Classroom fixtures cannot establish approval. |
| nfhs5-stunted-household-rf-v1 | Random forest using NFHS-5 India KR survey features | Offline research on current status. The feature contract is incompatible with the live three-score interface. |

LMS describes a distribution using a power L, median M and spread S. For a positive measurement x, the basic transform is ((x/M)^L − 1)/(L×S), with log(x/M)/S at L = 0. The engine also applies indicator-specific rules. Test against reference vectors across boundaries and verify missing, invalid and extreme values separately.

## Research design

The survey experiments split by survey cluster to reduce overlap between related records. Models use age, recorded sex, birth order and size, breastfeeding, illness indicators, maternal education, household wealth and residence. Compare against age and sex baselines. The stunting forest used 154,436 training rows and 51,589 held-out rows. The recorded seed was 42. Reported ROC-AUC measures ranking across cases and controls. It cannot establish a safe treatment threshold.

| Concurrent target | Mean cross-validation ROC-AUC | Holdout ROC-AUC (95% interval) | Baseline | Cases in highest-ranked fifth |
|---|---:|---:|---:|---:|
| Stunting | 0.636 | 0.635 (0.629–0.640) | 0.571 | 29.0% |
| Underweight | 0.623 | 0.622 (0.616–0.628) | 0.545 | 28.5% |
| Wasting | 0.573 | 0.580 (0.573–0.586) | 0.558 | 27.4% |

The stunting replay yielded 0.634892. TreeSHAP on 128 sampled holdout rows identified wealth, age and maternal education as the three largest mean absolute grouped contributions. These associations may encode disadvantage. They do not establish causation. The youngest subgroup had ROC-AUC 0.5723 versus 0.6304 at 12–23 months. Urban and rural results were 0.6114 and 0.6333. Subgroup intervals were unavailable. These comparisons cannot demonstrate fairness.

## Release safeguards and evidence limits

Keep the survey, fitted objects and individual predictions outside the repository. Preserve source permissions. IFCT data are excluded. USDA candidate matches require verification of preparation, portions and local equivalence. Do not infer consent, allergy safety or eligibility from missing values. Review translated guidance and its source and approval record before use.

Version, reference, configuration and visit changes can invalidate results. Monitor method, version, elapsed time, unavailable responses and unexpected shifts in unknown levels without logging child identifiers. Optional comparison failures leave deterministic rules authoritative. A required service failure must remain visible. Stop rollout if data leaks, stale assessments or unsafe results appear.

The recorded Windows benchmark of 200 warm synthetic iterations reported a second-run median of 0.0456 ms and p95 of 0.0602 ms for growth plus rules. This excludes transport and storage. No independent clinical accuracy estimate for the deployed rules, recommendation quality or longitudinal prediction follows from the NFHS results.

## Reproduction and references

From ml/ use the project environment and run `.\.venv\Scripts\python.exe -m pytest -q -rs`. For a synthetic timing run use `.\.venv\Scripts\python.exe -m experiments.integration_checks --iterations 200`. Authorised survey users can supply --kr with a private path. Record the Git revision, package versions, data release, seed, cohort counts and skipped tests.

See docs/ml/01_sources.md for references, 09_validation_report.md for growth checks, 17_week8_risk_evaluation.md for cluster evaluation, 13_week7_food_evidence.md for food provenance and 22_week13_model_card.md for subgroup counts and Brier scores.
