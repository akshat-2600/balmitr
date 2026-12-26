"""Train an offline research model on authorized linked, de-identified visit pairs."""
import argparse
import hashlib
import json
from pathlib import Path

import numpy as np
import pandas as pd
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import brier_score_loss, roc_auc_score
from sklearn.model_selection import GroupShuffleSplit

from balmitr_ml.visit_forecast import FEATURES, VERSION, predict, read_model


def train(df):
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
    split = GroupShuffleSplit(n_splits=1, test_size=0.25, random_state=42)
    fit, test = next(split.split(X, y, groups=df.child_key.astype(str).str.strip()))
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
    replay = [predict(restored, {"ok": True, "indicators": {
        key: {"z": float(value)} for key, value in zip(FEATURES, row, strict=True)}}) for row in X[test]]
    if not np.allclose(scores, replay, atol=1e-10, rtol=0):
        raise ValueError("Export changed predictions")
    metrics = dict(train_pairs=len(fit), test_pairs=len(test), auc=roc_auc_score(y[test], scores),
                   brier=brier_score_loss(y[test], scores),
                   constant_brier=brier_score_loss(y[test], np.full(len(test), y[fit].mean())))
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
