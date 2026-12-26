# Week 8 screening evaluation

The current choice is the provisional deterministic baseline for synthetic records.
The priority score ranks rule flags. It is neither a probability nor a prediction of future deterioration.
The UI shows the rule version, the factors in weight order and a separate weight direction.
A single usable visit supports a level but no direction. Insufficient or implausible inputs yield unknown.

## Week 8 NFHS-5 results

The three local runs compared logistic regression and random forest across three feature
sets each. All 90 training folds finished. Each configuration used 200 cluster bootstrap
replicates for the holdout intervals. The table shows the household-feature random forest,
which had the highest mean grouped ROC-AUC for each outcome. The baseline column gives
the better age-and-sex model on the same holdout.

| Current status | Mean CV ROC-AUC | Holdout ROC-AUC (95% interval) | Baseline ROC-AUC | Holdout average precision | Cases captured in top 20% |
|---|---:|---:|---:|---:|---:|
| [Stunting](week8_cv_stunted.md) | 0.636 | 0.635 (0.629–0.640) | 0.571 | 0.471 | 29.0% |
| [Underweight](week8_cv_underweight.md) | 0.623 | 0.622 (0.616–0.628) | 0.545 | 0.409 | 28.5% |
| [Wasting](week8_cv_wasted.md) | 0.573 | 0.580 (0.573–0.586) | 0.558 | 0.235 | 27.4% |

The stunting forest is the strongest candidate for offline explanation work.
For wasting, the logistic model scored 0.579 on the holdout and captured the same
27.4% of cases at the reported precision. The small difference gives little reason
to prefer the forest for that outcome. The comparisons are exploratory because the
script also uses holdout scores to rank candidates.

These survey outcomes differ from the app's longitudinal screening question. Some
predictors are unavailable at the point of measurement. No compatible validated artifact
was selected for deployment. The offline explanation experiment uses the stunting
random forest with household predictors and the same cluster split.
Rule reasons are direct flags, never presented as SHAP values.

## TreeSHAP results

The developer's local run of `nfhs5-stunted-household-rf-v1` used 154,436 training
rows and reproduced the holdout ROC-AUC of 0.634892. TreeSHAP completed for 128
randomly sampled holdout records (seed 42) with SHAP 0.54.1 and joblib 1.6.0.
The export passed its probability reconstruction check. All ten NFHS tests passed.

| Feature | Mean absolute contribution to positive-class probability |
|---|---:|
| wealth | 0.045247 |
| age_months | 0.043862 |
| mother_education | 0.030284 |
| birth_order | 0.013427 |
| breastfeeding | 0.011943 |
| female | 0.010031 |
| size_at_birth | 0.004660 |
| residence | 0.004602 |
| fever | 0.001226 |
| diarrhoea | 0.000758 |
| cough | 0.000670 |

Wealth and age contributed similar magnitudes on this sample. Absolute values
hide direction, and this sample alone cannot establish a stable feature ranking.
Do not use this ranking to prioritize individual children.

## Offline explanation export

Install the optional requirements from ml/requirements-shap.txt in the experiment
environment. From ml, run the following with an authorized local file and a fresh private directory.

```powershell
.\.venv\Scripts\python.exe -u -m experiments.nfhs.explain_stunting --kr "$env:BALMITR_KR" --out "E:\Balmitr\data\experiments\week8-stunted-v1"
```

The command refits only the selected pipeline. It checks positive-class additivity on a
seeded sample of 128 holdout records and sums one-hot contributions within each original
feature before averaging absolute values. This describes the fitted model on a sample.
It does not establish causal effects. Keep pipeline.joblib and manifest.json private.
Only summary.md contains the aggregate report intended for review. Never register this
survey pipeline with the three-input Django worker.

## Reproduction

Only with an authorized local KR file and the existing experiment dependencies,
run from ml with the path stored in BALMITR_KR. Keep individual rows and artifacts out of Git.

```powershell
foreach ($target in "stunted","underweight","wasted") {
    .\.venv\Scripts\python.exe -m experiments.nfhs.train_screening_model --kr "$env:BALMITR_KR" --target $target --folds 5 --out "../docs/ml/week8_cv_$target.md"
}
```

The script refits the full preprocessing pipeline for each group-separated training fold
and reserves 25% of clusters for holdout evaluation. Clinical review remains outstanding.
No scoring thresholds or new clinical actions have been added.
