"""Sanity checks on the real WHO CSV tables. Skipped until the tables are installed."""
import pytest

from balmitr_ml.lms import lms_zscore
from balmitr_ml.reference import DATA_DIR, load_table

NEEDED = [DATA_DIR / "who2006" / f"wfa_{s}.csv" for s in ("boys", "girls")]


@pytest.mark.skipif(not all(p.exists() for p in NEEDED), reason="WHO CSV tables not installed")
@pytest.mark.parametrize("sex", ["boys", "girls"])
def test_wfa_table_covers_birth_to_5_years(sex):
    t = load_table("who2006", "wfa", sex)
    assert t.min_key() == 0
    assert t.max_key() == 1856
    assert len(t) == 1857                      # one row per day, no gaps


@pytest.mark.skipif(not all(p.exists() for p in NEEDED), reason="WHO CSV tables not installed")
@pytest.mark.parametrize("sex", ["boys", "girls"])
def test_wfa_table_values_are_valid_and_median_is_zero(sex):
    t = load_table("who2006", "wfa", sex)
    for day in (0, 1, 30, 365, 730, 1000, 1856):
        L, M, S = t.get(day)
        assert M > 0 and S > 0
        assert lms_zscore(M, L, M, S, adjust_tails=True) == pytest.approx(0.0, abs=1e-9)
