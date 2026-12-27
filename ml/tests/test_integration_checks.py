import pytest

from balmitr_ml import __version__
from experiments.integration_checks import benchmark, groups


def test_online_package_timing():
    result = benchmark(3)
    assert result["package"] == __version__
    assert result["rules"]
    assert result["p95_ms"] >= result["median_ms"] >= 0
    with pytest.raises(ValueError):
        benchmark(0)


def test_groups_suppress_small_and_single_class():
    np = pytest.importorskip("numpy")
    pd = pytest.importorskip("pandas")
    pytest.importorskip("sklearn")
    data = pd.DataFrame(dict(female=[0] * 100 + [1] * 10, residence=["urban"] * 110, age_months=[18] * 110))
    y = np.array([0, 1] * 55)
    rows = list(groups(data, y, y.astype(float)))
    assert len(rows) == 3
    assert all(row["auc"] == 1 and row["brier"] == 0 for row in rows)
    assert not list(groups(data, y * 0, y.astype(float)))
