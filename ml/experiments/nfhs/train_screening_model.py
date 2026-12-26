"""Small screening-model experiment on NFHS-5 (cross-sectional).

Question: using factors a worker could ask or observe (age, sex, birth order, size at birth,
breastfeeding, recent illness, and optionally household factors), how well can we flag children
who are currently stunted / underweight / wasted?  We compare against an age + sex baseline.

Run from the ml/ folder (needs requirements-experiments.txt):
    python -m experiments.nfhs.train_screening_model --kr "E:/Balmitr/data/dhs/IAKR....DTA" \
        --target wasted --out ../docs/ml/12_screening_model_report.md

Honest limits (also written into the report):
  * NFHS is a one-time survey: this finds ASSOCIATIONS, not future deterioration.
  * The app already measures weight and height, so a model of current status adds little for one
    child; its value is limited to ranking when measurements are missing or for risk factors.
  * The report has totals only. Do not commit the data or share it (DHS terms of use).
"""
import argparse
import sys
from time import monotonic

import numpy as np
import pandas as pd
from sklearn.compose import ColumnTransformer
from sklearn.ensemble import RandomForestClassifier
from sklearn.impute import SimpleImputer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import average_precision_score, roc_auc_score
from sklearn.model_selection import GroupKFold, GroupShuffleSplit
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import OneHotEncoder, StandardScaler

from .dhs_vars import (CATEGORICAL, CLUSTER_VAR, FEATURE_SETS, STATE_VAR, WEIGHT_VAR, build_features,
                       load_kr, make_target, needed_columns, sample_weight)

TOP_FRACTION = 0.2


def make_pipeline(model_name, columns):
    cats = [c for c in columns if c in CATEGORICAL]
    nums = [c for c in columns if c not in CATEGORICAL]
    num_steps = [("imp", SimpleImputer(strategy="median"))]
    if model_name == "logistic":
        num_steps.append(("scale", StandardScaler()))
    pre = ColumnTransformer([
        ("num", Pipeline(num_steps), nums),
        ("cat", Pipeline([("imp", SimpleImputer(strategy="most_frequent")),
                          ("oh", OneHotEncoder(handle_unknown="ignore"))]), cats),
    ])
    if model_name == "logistic":
        clf = LogisticRegression(max_iter=1000)
    else:
        clf = RandomForestClassifier(n_estimators=200, min_samples_leaf=50, n_jobs=-1, random_state=42)
    return Pipeline([("pre", pre), ("clf", clf)])


def top_fraction_capture(y, score, frac=TOP_FRACTION):
    """Of all children with the problem, what share is in the top `frac` by score; and precision there."""
    y = np.asarray(y)
    k = max(1, int(round(len(y) * frac)))
    idx = np.argsort(-np.asarray(score), kind="stable")[:k]
    positives = y.sum()
    return (y[idx].sum() / positives if positives else np.nan), y[idx].mean()


def metrics(y, score, w=None):
    capture, precision = top_fraction_capture(y, score)
    return {"roc_auc": roc_auc_score(y, score), "pr_auc": average_precision_score(y, score),
            "roc_auc_weighted": roc_auc_score(y, score, sample_weight=w) if w is not None else np.nan,
            "capture_top": capture, "precision_top": precision}


def cluster_bootstrap(y, score, groups, n_boot=200, seed=42, progress=None):
    """95% interval for roc_auc and capture_top by resampling clusters (children in a cluster are alike)."""
    rng = np.random.default_rng(seed)
    y, score, groups = np.asarray(y), np.asarray(score), np.asarray(groups)
    idx_by_group = pd.Series(np.arange(len(y))).groupby(groups).apply(lambda s: s.to_numpy()).to_list()
    aucs, caps = [], []
    interval = max(1, (n_boot + 9) // 10)
    for iteration in range(1, n_boot + 1):
        pick = rng.integers(0, len(idx_by_group), len(idx_by_group))
        idx = np.concatenate([idx_by_group[i] for i in pick])
        if y[idx].min() != y[idx].max():
            aucs.append(roc_auc_score(y[idx], score[idx]))
            caps.append(top_fraction_capture(y[idx], score[idx])[0])
        if progress and (iteration % interval == 0 or iteration == n_boot):
            progress(f"Bootstrap {iteration}/{n_boot} ({iteration / n_boot:.0%})")
    return (tuple(np.percentile(aucs, [2.5, 97.5])), tuple(np.nanpercentile(caps, [2.5, 97.5])))


def grouped_scores(model_name, X, y, groups, folds, progress):
    scores = []
    splits = GroupKFold(n_splits=folds).split(X, y, groups)
    for number, (train, valid) in enumerate(splits, 1):
        if progress:
            progress(f"Fold {number}/{folds} fitting")
        pipe = make_pipeline(model_name, X.columns).fit(X.iloc[train], y.iloc[train])
        prediction = pipe.predict_proba(X.iloc[valid])[:, 1]
        auc = roc_auc_score(y.iloc[valid], prediction)
        ap = average_precision_score(y.iloc[valid], prediction)
        if not np.isfinite([auc, ap]).all():
            raise ValueError("Insufficient class coverage for grouped validation")
        scores.append((auc, ap))
        if progress:
            progress(f"Fold {number}/{folds} complete | ROC-AUC {auc:.3f} | AP {ap:.3f}")
    mean_auc, mean_ap = np.mean(scores, axis=0)
    return {"cv_auc": mean_auc, "cv_ap": mean_ap}


def screening_split(df, target, seed=42):
    feats, missing = build_features(df)
    y, valid = make_target(df, target)
    keep = valid & df[WEIGHT_VAR].notna() & df[CLUSTER_VAR].notna()
    X, y, w = feats[keep], y[keep], sample_weight(df[WEIGHT_VAR])[keep]
    groups = (df[STATE_VAR].astype(str) + "_" + df[CLUSTER_VAR].astype(str))[keep] if STATE_VAR in df.columns \
        else df[CLUSTER_VAR][keep].astype(str)
    train_i, test_i = next(GroupShuffleSplit(n_splits=1, test_size=0.25, random_state=seed)
                           .split(X, y, groups=groups))
    return X, y, w, groups, train_i, test_i, missing


def run_experiment(df, target, n_boot=200, seed=42, feature_sets=None, folds=0, progress=None):
    X, y, w, groups, train_i, test_i, missing = screening_split(df, target, seed)
    results = []
    if progress:
        progress(f"Split complete | training {len(train_i):,} | holdout {len(test_i):,}")
    for set_name, cols in (feature_sets or FEATURE_SETS).items():
        cols = [c for c in cols if c in X.columns]
        if set_name != "age_sex" and cols == [c for c in FEATURE_SETS["age_sex"] if c in X.columns]:
            continue                                   # nothing extra available for this set
        for model_name in ("logistic", "random_forest"):
            label = f"{set_name} / {model_name}"
            if progress:
                progress(f"Starting {label}")
            cv = {}
            if folds:
                cv = grouped_scores(model_name, X.iloc[train_i][cols], y.iloc[train_i],
                                    groups.iloc[train_i], folds, progress)
            if progress:
                progress(f"Fitting {label} on all training rows for holdout evaluation")
            pipe = make_pipeline(model_name, cols).fit(X.iloc[train_i][cols], y.iloc[train_i])
            score = pipe.predict_proba(X.iloc[test_i][cols])[:, 1]
            yt, wt, gt = y.iloc[test_i].to_numpy(), w.iloc[test_i].to_numpy(), groups.iloc[test_i].to_numpy()
            m = metrics(yt, score, wt)
            if progress:
                progress(f"Holdout ROC-AUC {m['roc_auc']:.3f} | AP {m['pr_auc']:.3f} | Bootstrap 0/{n_boot}")
            auc_ci, cap_ci = cluster_bootstrap(yt, score, gt, n_boot=n_boot, seed=seed, progress=progress)
            if progress:
                progress(f"Completed {label}")
            results.append({"features": set_name, "model": model_name, **m, **cv, "auc_ci": auc_ci, "capture_ci": cap_ci})
    info = {"target": target, "n_train": len(train_i), "n_test": len(test_i),
            "prevalence_test": float(y.iloc[test_i].mean()), "missing_features": missing}
    info["folds"] = folds
    return pd.DataFrame(results), info


def decide(results):
    """Suggested rule: a richer model is worth keeping only if its AUC interval is clearly above the baseline's."""
    base = results[results["features"] == "age_sex"]
    if base.empty:
        return "No baseline available."
    best_base = base.sort_values("roc_auc", ascending=False).iloc[0]
    rich = results[results["features"] != "age_sex"]
    if rich.empty:
        return "No extra features were available, so no richer model was tested."
    best = rich.sort_values("roc_auc", ascending=False).iloc[0]
    if best["auc_ci"][0] > best_base["auc_ci"][1]:
        return (f"The best richer model ({best['features']}, {best['model']}) is clearly above the age + sex baseline "
                f"(its lower 95% limit {best['auc_ci'][0]:.3f} > the baseline's upper limit {best_base['auc_ci'][1]:.3f}).")
    return ("No richer model is clearly better than the age + sex baseline "
            f"(best richer lower limit {best['auc_ci'][0]:.3f} vs baseline upper limit {best_base['auc_ci'][1]:.3f}).")


def write_report(results, info, path):
    L = ["# Screening model experiment on NFHS-5", "",
         "Generated by `experiments/nfhs/train_screening_model.py`. Totals only; no child-level data.", "",
         f"- Target: **{info['target']}** (DHS WHO z-score below -2)",
         f"- Children: {info['n_train']} train, {info['n_test']} test (split by cluster, so siblings and neighbours never cross)",
         f"- Share with the problem in the test set: {info['prevalence_test'] * 100:.1f}%",
         f"- Variables not found in the file: {', '.join(info['missing_features']) or 'none'}", "",
         f"Metrics on the test set. 'Caught in top {int(TOP_FRACTION * 100)}%' = share of children with the problem "
         f"found when flagging the {int(TOP_FRACTION * 100)}% highest scores (random flagging would catch "
         f"{int(TOP_FRACTION * 100)}%). Intervals are 95%, from resampling clusters.", "",
         "| Features | Model | ROC-AUC (95% interval) | PR-AUC | Caught in top 20% (95% interval) | Precision in top 20% |",
         "|---|---|---|---|---|---|"]
    for r in results.itertuples():
        L.append(f"| {r.features} | {r.model} | {r.roc_auc:.3f} ({r.auc_ci[0]:.3f}-{r.auc_ci[1]:.3f}) | {r.pr_auc:.3f} | "
                 f"{r.capture_top * 100:.1f}% ({r.capture_ci[0] * 100:.1f}-{r.capture_ci[1] * 100:.1f}) | "
                 f"{r.precision_top * 100:.1f}% |")
    if info.get("folds"):
        L += ["", f"## Training set only, {info['folds']} cluster-separated folds", "",
              "| Features | Model | Mean ROC-AUC | Mean average precision |", "|---|---|---|---|"]
        for r in results.itertuples():
            L.append(f"| {r.features} | {r.model} | {r.cv_auc:.3f} | {r.cv_ap:.3f} |")
    L += ["", "## Suggested decision", "", decide(results), "",
          "## Limits", "",
          "- NFHS is a one-time survey, so this shows associations with CURRENT status, not who will worsen later.",
          "- BalMitr already measures weight and height, so for one measured child the WHO rules are more accurate than any model here.",
          "- Survey design (clusters, strata) is only partly handled; do not quote these numbers as national estimates.",
          "- Some variables may not be collected in the app (illness, breastfeeding, size at birth).",
          "- Ship the rule-based risk level. Treat any model as an experiment unless the team agrees otherwise.", ""]
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(L))


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--kr", required=True)
    ap.add_argument("--target", choices=["stunted", "underweight", "wasted", "any"], default="wasted")
    ap.add_argument("--out", default="../docs/ml/12_screening_model_report.md")
    ap.add_argument("--limit", type=int, default=0, help="use a random sample of this many children (quick test)")
    ap.add_argument("--n-boot", type=int, default=200)
    ap.add_argument("--folds", type=int, choices=range(2, 11), default=5)
    args = ap.parse_args(argv)
    started = monotonic()

    def progress(message):
        elapsed = int(monotonic() - started)
        print(f"[{elapsed // 60:02d}:{elapsed % 60:02d}] [{args.target}] {message}", file=sys.stderr, flush=True)

    progress("Loading NFHS data")
    df = load_kr(args.kr, needed_columns())
    if args.limit and len(df) > args.limit:
        df = df.sample(args.limit, random_state=42)
    progress(f"Preparing features for {len(df):,} rows")
    results, info = run_experiment(df, args.target, n_boot=args.n_boot, folds=args.folds, progress=progress)
    print(results.to_string(index=False))
    print("\n" + decide(results))
    write_report(results, info, args.out)
    progress(f"Report written to {args.out}")


if __name__ == "__main__":
    main()
