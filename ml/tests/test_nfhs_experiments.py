"""Tests for the NFHS experiment code using SYNTHETIC data made in the test.
Synthetic data only proves the code runs; it says nothing about NFHS results."""
import hashlib
import json
from pathlib import Path

import numpy as np
import pandas as pd
import pytest

pytest.importorskip("sklearn")

from experiments.nfhs import dhs_vars, train_screening_model as tsm, validate_engine as ve  # noqa: E402


def synthetic_kr(n=3000, seed=0):
    rng = np.random.default_rng(seed)
    age = rng.integers(0, 60, n)
    sex = rng.integers(1, 3, n)
    cluster = rng.integers(1, 200, n)
    risk = 0.02 * age + rng.normal(0, 1, n)
    df = pd.DataFrame({
        "b4": sex, "hw1": age, "hw2": rng.integers(40, 180, n), "hw3": rng.integers(500, 1100, n),
        "hw70": np.round(-risk * 100), "hw71": np.round(-risk * 90), "hw72": np.round(-risk * 80),
        "v005": rng.integers(300000, 3000000, n), "v001": cluster, "v024": cluster % 7,
        "bord": rng.integers(1, 9, n), "m18": rng.integers(1, 6, n), "m4": rng.choice([94, 95, 6, 12, 99], n),
        "h11": rng.choice([0, 1, 2, 8], n), "h22": rng.choice([0, 1, 8], n), "h31": rng.choice([0, 1, 2], n),
        "v025": rng.integers(1, 3, n), "v106": rng.integers(0, 4, n), "v190": rng.integers(1, 6, n),
    })
    df.loc[::25, "hw70"] = 9998            # flagged
    df.loc[::40, "hw2"] = 9999             # missing weight
    return df


def test_private_stunting_export(tmp_path):
    pytest.importorskip("shap")
    from experiments.nfhs import explain_stunting as experiment

    df = synthetic_kr(1000)
    out = tmp_path / "private"
    experiment.export(df, out, sample_size=16)
    manifest = json.loads((out / "manifest.json").read_text(encoding="utf-8"))
    assert manifest["experimental"] and manifest["shap_rows"] == 16
    assert manifest["sha256"] == hashlib.sha256((out / "pipeline.joblib").read_bytes()).hexdigest()
    values = manifest["mean_absolute_grouped_shap"]
    assert set(values) == set(dhs_vars.FEATURE_SETS["plus_household"])
    assert all(np.isfinite(value) and value >= 0 for value in values.values())
    assert "TreeSHAP" in (out / "summary.md").read_text(encoding="utf-8")
    with pytest.raises(FileExistsError):
        experiment.export(df, out)
    with pytest.raises(ValueError, match="outside the repository"):
        experiment.export(df, Path(__file__).parent / "private")


def test_cleaning_helpers():
    assert dhs_vars.dhs_z(pd.Series([-250, 9998, 100, 9999])).tolist()[0] == -2.5
    z = dhs_vars.dhs_z(pd.Series([-250, 9998, 100, 9999]))
    assert z.isna().tolist() == [False, True, False, True]
    t = dhs_vars.dhs_tenths(pd.Series([95, 9999, 0, 1100]))
    assert t.tolist()[0] == 9.5 and t.isna().tolist() == [False, True, True, False]
    assert dhs_vars.sex_letter(pd.Series([1, 2, 9])).tolist()[:2] == ["M", "F"]
    assert dhs_vars.sample_weight(pd.Series([1500000])).iloc[0] == 1.5


def test_build_features_and_missing_report():
    df = synthetic_kr(200)
    f, missing = dhs_vars.build_features(df)
    assert missing == [] and set(f.columns) >= {"age_months", "female", "breastfeeding", "diarrhoea", "wealth"}
    assert set(f["breastfeeding"].dropna()) <= {"never", "still", "stopped"}
    assert set(f["diarrhoea"].dropna()) <= {0.0, 1.0} and f["diarrhoea"].isna().any()      # code 8 -> NaN
    f2, missing2 = dhs_vars.build_features(df.drop(columns=["m18", "v190"]))
    assert set(missing2) == {"size_at_birth", "wealth"} and "wealth" not in f2.columns


def test_targets():
    df = synthetic_kr(300)
    y, valid = dhs_vars.make_target(df, "stunted")
    assert valid.sum() < len(df) and set(y[valid]) <= {0, 1}
    ya, va = dhs_vars.make_target(df, "any")
    assert va.sum() <= valid.sum()


def test_load_kr_reads_only_needed_columns(tmp_path):
    df = synthetic_kr(100)
    df["unneeded_big_col"] = 1
    path = tmp_path / "fake.dta"
    df.to_stata(path, write_index=False)
    out = dhs_vars.load_kr(path)
    assert "unneeded_big_col" not in out.columns and "hw70" in out.columns and len(out) == 100


def test_screening_experiment_runs_and_report_is_written(tmp_path):
    df = synthetic_kr(3000)
    messages = []
    results, info = tsm.run_experiment(df, "stunted", n_boot=20, folds=2, progress=messages.append)
    assert "Starting age_sex / logistic" in messages
    assert messages.count("Fold 1/2 fitting") == len(results)
    assert sum(msg.startswith("Fold 2/2 complete") for msg in messages) == len(results)
    assert messages.count("Bootstrap 20/20 (100%)") == len(results)
    assert "Completed plus_household / random_forest" in messages
    assert results["cv_auc"].between(0, 1).all()
    assert results["cv_ap"].between(0, 1).all()
    assert set(results["features"]) == {"age_sex", "child_factors", "plus_household"}
    assert set(results["model"]) == {"logistic", "random_forest"}
    assert results["roc_auc"].between(0, 1).all() and info["n_test"] > 500
    assert info["n_train"] + info["n_test"] <= len(df)
    out = tmp_path / "report.md"
    tsm.write_report(results, info, out)
    text = out.read_text(encoding="utf-8")
    assert "Suggested decision" in text and "Limits" in text


def test_split_is_by_cluster():
    df = synthetic_kr(2000)
    feats, _ = dhs_vars.build_features(df)
    y, valid = dhs_vars.make_target(df, "wasted")
    from sklearn.model_selection import GroupShuffleSplit
    g = df["v001"].astype(str)
    tr, te = next(GroupShuffleSplit(n_splits=1, test_size=0.25, random_state=42).split(feats, y, groups=g))
    assert not set(g.iloc[tr]) & set(g.iloc[te])


def test_top_fraction_and_decision():
    y = np.array([1, 1, 0, 0, 0, 0, 0, 0, 0, 0])
    assert tsm.top_fraction_capture(y, np.array([9, 8, 1, 1, 1, 1, 1, 1, 1, 1]), 0.2) == (1.0, 1.0)
    res = pd.DataFrame([
        {"features": "age_sex", "model": "logistic", "roc_auc": 0.6, "auc_ci": (0.58, 0.62)},
        {"features": "child_factors", "model": "random_forest", "roc_auc": 0.7, "auc_ci": (0.68, 0.72)},
    ])
    assert "clearly above" in tsm.decide(res)
    res2 = pd.DataFrame([
        {"features": "age_sex", "model": "logistic", "roc_auc": 0.6, "auc_ci": (0.58, 0.62)},
        {"features": "child_factors", "model": "random_forest", "roc_auc": 0.7, "auc_ci": (0.60, 0.72)},
    ])
    assert "No richer model is clearly better" in tsm.decide(res2)


def test_validate_engine_against_itself(fake_dir):
    """Build 'DHS' z-scores from our own engine on fake tables: differences must be about zero."""
    rng = np.random.default_rng(1)
    n = 200
    work = pd.DataFrame({"sex": rng.choice(["M", "F"], n), "age_months": rng.integers(0, 59, n),
                         "weight_kg": rng.uniform(5, 15, n), "height_cm": rng.uniform(60, 105, n),
                         "w": rng.uniform(0.3, 3, n)})
    for k in ve.INDICATORS:
        work[f"dhs_{k}"] = 0.0
    first = ve.run_engine(work, data_dir=fake_dir)
    for k in ve.INDICATORS:
        first[f"dhs_{k}"] = first[f"our_{k}"]
    summary = ve.summarise(first)
    assert (summary["mean_abs_diff"] < 1e-9).all() and (summary["same_category"] == 1.0).all()
    noisy = first.copy()
    noisy["dhs_waz"] = noisy["our_waz"] + 0.5
    s2 = ve.summarise(noisy).set_index("indicator")
    assert s2.loc["waz", "mean_diff"] == pytest.approx(-0.5, abs=1e-6)


def test_validate_prepare_and_report(tmp_path):
    df = synthetic_kr(300)
    work = ve.prepare(df)
    assert {"sex", "age_months", "weight_kg", "height_cm", "w", "dhs_waz"} <= set(work.columns)
    summary = pd.DataFrame([{"indicator": "waz", "n": 10, "mean_diff": 0.01, "mean_abs_diff": 0.02, "p95_abs_diff": 0.05,
                             "within_01": 0.9, "within_025": 0.99, "same_category": 0.95, "prev_dhs": 30.0, "prev_ours": 30.5}])
    out = tmp_path / "r.md"
    ve.write_report(summary, out, 10, 0.5)
    assert "| waz | 10 |" in out.read_text(encoding="utf-8")
