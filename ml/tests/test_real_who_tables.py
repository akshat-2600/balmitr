"""Sanity checks on the real WHO CSV tables. Skipped until the tables are installed.

If a range check fails, open the WHO Excel file and look at the first and last row.
Then tell your team: our expectation may be wrong, or the conversion may have gone wrong.
"""
import pytest

from balmitr_ml.lms import lms_zscore
from balmitr_ml.reference import DATA_DIR, load_table

# (source, indicator, expected first key, expected last key, step)
EXPECTED = [
    ("who2006", "wfa", 0, 1856, 1), ("who2006", "lhfa", 0, 1856, 1), ("who2006", "bfa", 0, 1856, 1),
    ("who2006", "wfl", 45.0, 110.0, 0.1), ("who2006", "wfh", 65.0, 120.0, 0.1),
    ("who2007", "wfa", (60, 61), 120, 1), ("who2007", "hfa", (60, 61), 228, 1), ("who2007", "bfa", (60, 61), 228, 1),
]
CASES = [(s, i, a, b, st, sex) for s, i, a, b, st in EXPECTED for sex in ("boys", "girls")]


def installed(source, indicator, sex):
    return (DATA_DIR / source / f"{indicator}_{sex}.csv").exists()


@pytest.mark.parametrize("source,indicator,first,last,step,sex", CASES)
def test_table_range_and_values(source, indicator, first, last, step, sex):
    if not installed(source, indicator, sex):
        pytest.skip("WHO CSV table not installed")
    t = load_table(source, indicator, sex)
    ok_first = t.min_key() in first if isinstance(first, tuple) else t.min_key() == first
    assert ok_first, f"first key is {t.min_key()}"
    assert t.max_key() == last, f"last key is {t.max_key()}"
    assert len(t) == round((t.max_key() - t.min_key()) / step) + 1, "table has gaps or duplicates"
    for key in (t.min_key(), (t.min_key() + t.max_key()) / 2, t.max_key()):
        key = round(key, 1)
        row = t.get(key)
        if row is None:           # the middle key may fall between rows
            continue
        L, M, S = row
        assert M > 0 and S > 0
        assert lms_zscore(M, L, M, S, adjust_tails=True) == pytest.approx(0.0, abs=1e-9)
