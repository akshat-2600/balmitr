import json
from pathlib import Path

import pytest

from balmitr_ml.lms import lms_zscore
from balmitr_ml.reference import load_table
from scripts.export_offline_lms import export, integer


def test_full_reference_round_trip():
    asset, vectors = export()
    assert asset["provisional"] is True
    assert len(asset["tables"]) == 16
    for name, table in asset["tables"].items():
        source, filename = name.split("/")
        indicator, sex = filename.split("_")
        reference = load_table(source, indicator, sex)
        flat = table["lms"]
        assert len(flat) == len(reference) * 3
        for i in range(len(reference)):
            key = table["start"] + i
            triple = tuple(v / asset["scale"] for v in flat[i * 3:i * 3 + 3])
            assert triple == reference.get(key / 10 if table["unit"] == "mm" else key)
    assert len(vectors["cases"]) == 48
    for case in vectors["cases"]:
        table = asset["tables"][case["table"]]
        offset = 3 * (case["key"] - table["start"])
        triple = [v / asset["scale"] for v in table["lms"][offset:offset + 3]]
        expected = lms_zscore(case["x"], *triple, adjust_tails=table["tails"])
        assert abs(expected - case["z"]) <= vectors["tolerance"]


def test_android_assets_match_export():
    root = Path(__file__).resolve().parents[2]
    if not (root / "android").exists():
        pytest.skip("Standalone ML checkout without Android")
    folder = root / "android/app/src/main/assets/growth"
    for file, expected in zip(("lms.json", "lms_vectors.json"), export()):
        assert json.loads((folder / file).read_text(encoding="utf-8")) == expected


@pytest.mark.parametrize("value", ["NaN", "Infinity", "0.000001", "1000000"])
def test_reject_unrepresentable_values(value):
    with pytest.raises(ValueError):
        integer(value, 100000)
