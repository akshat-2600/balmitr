import hashlib

import pandas as pd
import pytest

from balmitr_ml.visit_forecast import predict, read_model
from experiments.review_risk import compare, labels


def test_paired_export_and_missing_features():
    pytest.importorskip("sklearn")
    from experiments.train_visit_forecast import train

    df = pd.DataFrame([dict(child_key=str(i), waz=i % 3, haz=-1, whz=0, weight_kg=10,
                            next_weight_kg=weight, days_to_next=45)
                       for i in range(24) for weight in (9, 11)])
    data, digest, metrics = train(df)
    assert metrics["test_pairs"] == 12
    assert digest == hashlib.sha256(data).hexdigest()
    model = read_model(data, digest)
    assert predict(model, {"ok": True, "indicators": {}}) is None
    with pytest.raises(ValueError):
        read_model(data, "wrong")
    df.loc[0, "days_to_next"] = 0
    with pytest.raises(ValueError):
        train(df)


@pytest.mark.parametrize("column", ["weight_kg", "next_weight_kg"])
@pytest.mark.parametrize("value", [0, -1])
def test_reject_nonpositive_weight_in_either_visit(column, value):
    pytest.importorskip("sklearn")
    from experiments.train_visit_forecast import train

    df = pd.DataFrame([dict(child_key="a", waz=0, haz=0, whz=0, weight_kg=10,
                            next_weight_kg=11, days_to_next=45)] * 2)
    df.loc[1, column] = value
    with pytest.raises(ValueError, match="Invalid inputs or visit interval"):
        train(df)


def test_review_counts_and_rejections(tmp_path):
    counts = compare({"a": "high", "b": "watch"}, {"a": "unknown", "b": "watch"})
    assert counts["missed_high"] == counts["disagreements"] == 1
    assert counts["prediction_unknown"] == 1
    assert counts["high_sensitivity"] == 0
    assert counts["high_precision_known_reference"] is None
    uncertain = compare({"a": "unknown"}, {"a": "high"})
    assert uncertain["reference_unknown"] == 1
    assert uncertain["high_sensitivity"] is None
    with pytest.raises(ValueError):
        compare({"a": "low"}, {"b": "low"})
    source = tmp_path / "review.csv"
    source.write_text("case_key,level\na,high\na,watch\n", encoding="utf-8")
    with pytest.raises(ValueError):
        labels(source)
