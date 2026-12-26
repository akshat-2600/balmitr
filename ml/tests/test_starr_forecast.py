"""Only synthetic fixtures. No network or private cohort needed."""
import json
from pathlib import Path

import pandas as pd
import pytest

pytest.importorskip("sklearn")

from experiments.starr_forecast import prepare, run  # noqa: E402
from experiments.validate_visit_forecast import evaluate  # noqa: E402


def files(folder, weights, heights):
    for kind, field, data in [("weight", "jit_weightkg", weights), ("height", "jit_heightcm", heights)]:
        table = pd.DataFrame(data, columns=["anon_id", "sex", "AgeBabyDays", field])
        table.to_csv(folder / f"starr_source_{kind}_data_jittered.txt", sep="\t", index=False)


def test_intervals_duplicates_and_same_day_linkage(tmp_path):
    weights = []
    heights = []
    for i, gap in enumerate([29, 30, 60, 61, 45, 45, 45]):
        weights.extend([(i, "male", 365, 9.5), (i, "male", 365 + gap, 9.4)])
        heights.append((i, "male", 366 if i == 4 else 365, 76))
    weights += [(5, "male", 375, 9.3), (6, "male", 365, 9.8)]
    files(tmp_path, weights[::-1], heights)
    pairs, checks, counts = prepare(tmp_path)
    assert set(pairs.child_key) == {"1", "2"}
    assert counts["jitter_sensitive"] == 2
    assert len(checks) == 2 and "child_key" not in checks


def test_starr_export_and_independent_replay():
    from tempfile import TemporaryDirectory

    with TemporaryDirectory() as temp:
        folder = Path(temp)
        weights, heights = [], []
        for i in range(40):
            weights.extend([(i, "female", 365, 9), (i, "female", 410, 8.7 if i % 2 else 9.3)])
            heights.append((i, "female", 365, 74))
        files(folder, weights, heights)
        pairs, _, _ = prepare(folder)
        out = folder / "experiment"
        run(folder, out)
        summary = json.loads((out / "aggregate.json").read_text())
        assert summary["train_children"] + summary["test_children"] == 40
        assert summary["holdout_outside_jitter_band"]["pairs"] == summary["test_pairs"]
        model = (out / "forecast.json").read_bytes()
        with pytest.raises(ValueError, match="Overlapping"):
            evaluate(model, summary["model_sha256"], pairs, pairs)
        second = pairs.assign(child_key="second-" + pairs.child_key.astype(str))
        result = evaluate(model, summary["model_sha256"], pairs, second)
        assert result["children"] == 40
        assert result["auc"] == pytest.approx(0.5)
        with pytest.raises(FileExistsError):
            run(folder, out)
