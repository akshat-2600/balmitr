"""Offline Week 8 experiment. Export a private forest and aggregate explanations."""
import argparse
import hashlib
import json
from pathlib import Path
from tempfile import TemporaryDirectory

import joblib
import numpy as np
import shap
import sklearn
from sklearn.metrics import roc_auc_score

from .dhs_vars import FEATURE_SETS, load_kr, needed_columns
from .train_screening_model import make_pipeline, screening_split

VERSION = "nfhs5-stunted-household-rf-v1"
SEED = 42


def feature_groups(pre):
    """Map numeric and one-hot columns back to their original survey features."""
    groups = {}
    for name, transformer, columns in pre.transformers_:
        if name == "remainder":
            continue
        offset = pre.output_indices_[name].start
        widths = [1] * len(columns) if name == "num" else [len(c) for c in transformer["oh"].categories_]
        for column, width in zip(columns, widths, strict=True):
            groups[column] = slice(offset, offset + width)
            offset += width
        if offset != pre.output_indices_[name].stop:
            raise ValueError("Unexpected preprocessing output width")
    return groups


def explain(pipe, sample):
    pre, forest = pipe["pre"], pipe["clf"]
    if list(forest.classes_) != [0, 1]:
        raise ValueError("Expected binary stunting labels")
    groups = feature_groups(pre)
    explainer = shap.TreeExplainer(forest, feature_perturbation="tree_path_dependent")
    totals = {key: 0.0 for key in groups}
    for start in range(0, len(sample), 16):
        matrix = pre.transform(sample.iloc[start:start + 16])
        if hasattr(matrix, "toarray"):
            matrix = matrix.toarray()
        values = np.asarray(explainer.shap_values(matrix))
        if values.shape != (*matrix.shape, 2) or not np.isfinite(values).all():
            raise ValueError("Unexpected SHAP output")
        positive = values[:, :, 1]
        reconstructed = explainer.expected_value[1] + positive.sum(axis=1)
        if not np.allclose(reconstructed, forest.predict_proba(matrix)[:, 1], atol=1e-5, rtol=0):
            raise ValueError("SHAP contributions do not reconstruct the positive-class probability")
        for key, indices in groups.items():
            totals[key] += float(np.abs(positive[:, indices].sum(axis=1)).sum())
        print(f"SHAP {start + len(matrix)}/{len(sample)}", flush=True)
    return {key: total / len(sample) for key, total in totals.items()}


def export(df, directory, sample_size=128):
    directory = directory.resolve()
    if directory.is_relative_to(Path(__file__).resolve().parents[3]):
        raise ValueError("Choose a private output folder outside the repository")
    if directory.exists():
        raise FileExistsError("Use a new output directory to preserve previous results")
    X, y, _, _, train, test, missing = screening_split(df, "stunted", SEED)
    columns = FEATURE_SETS["plus_household"]
    if set(columns).intersection(missing) or X.iloc[train][columns].isna().all().any():
        raise ValueError("Incomplete household feature set")
    if not 16 <= sample_size <= min(len(test), 1024):
        raise ValueError("Sample size must be 16 to 1024 and fit the holdout")
    print(f"Fitting {VERSION} on {len(train):,} training rows", flush=True)
    pipe = make_pipeline("random_forest", columns).fit(X.iloc[train][columns], y.iloc[train])
    held = X.iloc[test][columns]
    auc = float(roc_auc_score(y.iloc[test], pipe.predict_proba(held)[:, 1]))
    if not np.isfinite(auc):
        raise ValueError("Invalid holdout ROC-AUC")
    print(f"Holdout ROC-AUC {auc:.6f}. Starting TreeSHAP", flush=True)
    sample = held.sample(n=sample_size, random_state=SEED)
    importance = explain(pipe, sample)
    directory.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=directory.parent) as tmp:
        folder = Path(tmp) / VERSION
        folder.mkdir()
        model = folder / "pipeline.joblib"
        joblib.dump(pipe, model, compress=3)
        metadata = dict(version=VERSION, target="stunted", experimental=True, features=columns,
                        seed=SEED, train_rows=len(train), holdout_rows=len(test), holdout_auc=auc,
                        shap_rows=sample_size, mean_absolute_grouped_shap=importance,
                        sklearn=sklearn.__version__, shap=shap.__version__, joblib=joblib.__version__,
                        sha256=hashlib.sha256(model.read_bytes()).hexdigest())
        (folder / "manifest.json").write_text(json.dumps(metadata, indent=2, allow_nan=False), encoding="utf-8")
        lines = ["# Experimental NFHS-5 stunting forest", "", f"Version `{VERSION}`. Holdout ROC-AUC {auc:.6f}.",
                 f"TreeSHAP on {sample_size} randomly sampled holdout records (seed {SEED}).",
                 "One-hot contributions are summed per feature before taking absolute values.",
                 "Values describe model behaviour for current status. They do not establish causation",
                 "or predict future deterioration. For offline research only.", "",
                 "| Feature | Mean absolute contribution to positive-class probability |", "|---|---:|"]
        for key, value in sorted(importance.items(), key=lambda item: -item[1]):
            lines.append(f"| {key} | {value:.6f} |")
        (folder / "summary.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
        folder.rename(directory)
    print(f"Private export complete. Aggregate report: {directory / 'summary.md'}", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--kr", required=True)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--sample-size", type=int, default=128)
    args = parser.parse_args()
    print("Loading NFHS data", flush=True)
    export(load_kr(args.kr, needed_columns()), args.out, args.sample_size)


if __name__ == "__main__":
    main()
