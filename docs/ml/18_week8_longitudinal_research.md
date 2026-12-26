# Week 8 longitudinal research and independent review

Status — offline tooling only. No completed STARR training, external validation, WHO comparison or clinical approval is recorded here. The application continues using its existing rules. NFHS cross-sectional screening does not supply linked follow-up outcomes.

## Development cohort

Use the January 22, 2024 release of [Ley and Walters, Dryad](https://datadryad.org/dataset/doi:10.5061/dryad.4j0zpc8jf). Download both starr_source_height_data_jittered.txt and starr_source_weight_data_jittered.txt into the source directory below. Keep all inputs and outputs outside Git. Use a fresh output folder for every run.

```powershell
Set-Location E:\Balmitr\balmitr\ml
$source = "E:\Balmitr\data\starr"
$out = "E:\Balmitr\data\experiments\starr-v1"
.\.venv\Scripts\python.exe -m pytest tests\test_starr_forecast.py tests\test_visit_forecast.py -q
.\.venv\Scripts\python.exe -u -m experiments.starr_forecast --directory $source --out $out
Rscript .\scripts\check_starr_anthro.R "$out\private_who_inputs.csv"
```

The R check requires the [WHO anthro package](https://worldhealthorganization.github.io/anthro/reference/anthro_zscores.html). Record its printed version and disagreement counts. Investigate any missing score or absolute difference above 0.01 before interpreting results. This engineering tolerance is unrelated to clinical decision thresholds.

The endpoint is a lower recorded weight at the next consecutive weight visit 30–60 days later. Match baseline height on child, sex and day. Ambiguous measurements and warnings are excluded. Position is assumed lying before day 731 and standing thereafter. Oedema is assumed absent for calculation only. Height is rounded to 0.1 cm. These assumptions are shared with the R check. Software agreement cannot verify them.

The existing logistic regression uses baseline WAZ, HAZ and WHZ. A random 25% of children are held out with seed 42. Metrics weight each visit pair equally, so frequent visitors contribute more. Compare Brier score to a constant training prevalence and inspect mean prediction versus observed rate, average precision and ROC-AUC. The publisher perturbed weight by up to 0.075 kg per observation and height by up to 0.2 cm. The secondary analysis excludes absolute changes up to 0.15 kg on the same holdout without refitting. It reports only counts if a class is absent. Selection by observed outcome changes the sample and cannot correct noisy predictors. The US infant cohort does not establish validity for Indian children.

## Independent evaluation

Freeze the report, input hashes, model digest and eligibility criteria before opening a second authorized cohort. Use the original development files and a separate CSV with child_key,waz,haz,whz,weight_kg,next_weight_kg,days_to_next. Require comparable measurement methods and a consistent pseudonym system. Verify provenance and disjoint participants independently. The key check cannot detect renamed children or authenticate the supplied development data.

```powershell
$digest = (Get-Content "$out\aggregate.json" -Raw | ConvertFrom-Json).model_sha256
.\.venv\Scripts\python.exe -m experiments.validate_visit_forecast --model "$out\forecast.json" --sha256 $digest --development $source --independent "E:\Balmitr\data\validation\pairs.csv"
```

The external constant comparator uses the entire development cohort. Review missing visits, selection effects, calibration, uncertainty clustered by child and performance across ages, sexes and sites before considering operational use. Do not tune on the independent cohort.

## Clinical priority review

Freeze the rules version and outputs. Agree on intended use, case selection and acceptable missed-high rates before reviewing results. Have independent qualified reviewers assign high, watch, low or unknown to representative cases while blinded to rule outputs. Record adjudication of disagreements and the review date separately. Provide two private CSVs with case_key,level and one row per case.

```powershell
.\.venv\Scripts\python.exe -m experiments.review_risk --reference "E:\Balmitr\data\validation\reference.csv" --predictions "E:\Balmitr\data\validation\predictions.csv"
```

An unknown prediction for a high reference counts as missed. High precision excludes unknown references. Undefined ratios are null. Investigate every missed high and report unknown counts. The review concerns rule priorities, a different endpoint from weight change. No script grants approval. Keep individual observations and model files private.
