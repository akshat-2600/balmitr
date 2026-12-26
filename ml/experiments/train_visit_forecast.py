"""Train an offline research model on authorized linked, de-identified visit pairs."""
import argparse
import hashlib
import json
from pathlib import Path

import numpy as np
import pandas as pd
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import average_precision_score, brier_score_loss, roc_auc_score
from sklearn.model_selection import GroupShuffleSplit

from balmitr_ml.visit_forecast import FEATURES, VERSION, predict, read_model


def paired_inputs(df):
    fields = ["child_key", *FEATURES, "weight_kg", "next_weight_kg", "days_to_next"]
    if set(df.columns) != set(fields) or df.empty or df.isna().any().any():
        raise ValueError("Supply complete visit pairs with only the documented fields")
    if df.child_key.astype(str).str.strip().eq("").any():
        raise ValueError("Missing child grouping key")
    numeric = df[fields[1:]].apply(pd.to_numeric, errors="raise")
    weights = numeric[["weight_kg", "next_weight_kg"]].to_numpy()
    if (not np.isfinite(numeric.to_numpy()).all() or (weights <= 0).any()
            or not numeric.days_to_next.between(30, 60).all() or (numeric.days_to_next % 1 != 0).any()):
        raise ValueError("Invalid inputs or visit interval")
    X = numeric[FEATURES].to_numpy(dtype=float)
    y = (numeric.next_weight_kg < numeric.weight_kg).to_numpy(dtype=int)
    return X, y, df.child_key.astype(str).str.strip()


def performance(y, scores):
    if len(np.unique(y)) != 2:
        raise ValueError("Both outcomes required for evaluation")
    return dict(auc=float(roc_auc_score(y, scores)), average_precision=float(average_precision_score(y, scores)),
                observed_rate=float(y.mean()), mean_prediction=float(np.mean(scores)),
                brier=float(brier_score_loss(y, scores)))


def replay_scores(model, rows):
    values = [predict(model, {"ok": True, "indicators": {
        key: {"z": float(value)} for key, value in zip(FEATURES, row, strict=True)}}) for row in rows]
    if None in values:
        raise ValueError("An input could not be scored")
    return np.asarray(values)


def train(df, *, uncertainty_kg=None):
    X, y, groups = paired_inputs(df)
    split = GroupShuffleSplit(n_splits=1, test_size=0.25, random_state=42)
    fit, test = next(split.split(X, y, groups=groups))
    if any(len(np.unique(y[ids])) != 2 for ids in (fit, test)):
        raise ValueError("Both outcomes required in each child-separated split")
    clf = LogisticRegression(max_iter=1000).fit(X[fit], y[fit])
    if clf.n_iter_[0] >= clf.max_iter:
        raise ValueError("Training did not converge")
    scores = clf.predict_proba(X[test])[:, 1]
    model = dict(version=VERSION, features=FEATURES, intercept=float(clf.intercept_[0]),
                 weights=clf.coef_[0].tolist())
    data = json.dumps(model, allow_nan=False).encode()
    digest = hashlib.sha256(data).hexdigest()
    restored = read_model(data, digest)
    replay = replay_scores(restored, X[test])
    if not np.allclose(scores, replay, atol=1e-10, rtol=0):
        raise ValueError("Export changed predictions")
    metrics = dict(train_pairs=len(fit), test_pairs=len(test), train_children=groups.iloc[fit].nunique(),
                   test_children=groups.iloc[test].nunique(), **performance(y[test], scores),
                   constant_brier=float(brier_score_loss(y[test], np.full(len(test), y[fit].mean()))))
    if uncertainty_kg is not None:
        if not np.isfinite(uncertainty_kg) or uncertainty_kg < 0:
            raise ValueError("Invalid change uncertainty")
        change = df.next_weight_kg.astype(float) - df.weight_kg.astype(float)
        stable = change.iloc[test].abs().to_numpy() > uncertainty_kg + 1e-8
        subset = dict(pairs=int(stable.sum()), decreases=int(y[test][stable].sum()))
        if len(np.unique(y[test][stable])) == 2:
            subset.update(performance(y[test][stable], scores[stable]))
        metrics["holdout_outside_jitter_band"] = subset
    return data, digest, metrics


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pairs", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[2]
    if any(p.resolve().is_relative_to(root) for p in (args.pairs, args.out)):
        parser.error("Keep pairs and model outside the repository")
    data, digest, metrics = train(pd.read_csv(args.pairs, dtype={"child_key": str}))
    with args.out.open("xb") as stream:
        stream.write(data)
    print(json.dumps(metrics))
    print("Experimental model SHA-256", digest)


if __name__ == "__main__":
    main()
