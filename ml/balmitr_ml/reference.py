"""Loads WHO LMS tables from CSV files in balmitr_ml/reference_data/.

File layout:  reference_data/<source>/<indicator>_<sex>.csv
    source    : who2006 (0-5 years) or who2007 (5-19 years)
    indicator : wfa, lhfa, wfl, wfh, bfa   (who2007: wfa, hfa, bfa)
    sex       : boys or girls
CSV columns:  key,L,M,S
    key = age in days (who2006), age in months (who2007),
          or length/height in cm (wfl, wfh)
"""
import csv
from pathlib import Path

DATA_DIR = Path(__file__).parent / "reference_data"

VALID_INDICATORS = {
    "who2006": {"wfa", "lhfa", "wfl", "wfh", "bfa"},
    "who2007": {"wfa", "hfa", "bfa"},
}


def normalize_sex(sex):
    s = str(sex).strip().lower()
    if s in ("m", "male", "boy", "boys"):
        return "boys"
    if s in ("f", "female", "girl", "girls"):
        return "girls"
    raise ValueError(f"sex must be M or F, got {sex!r}")


class LMSTable:
    """Lookup of (L, M, S) by key. Keys are rounded to 1 decimal."""

    def __init__(self, rows):
        self._rows = rows

    def __len__(self):
        return len(self._rows)

    def get(self, key):
        """Return (L, M, S) or None if the key is outside the table."""
        return self._rows.get(round(float(key), 1))

    def min_key(self):
        return min(self._rows)

    def max_key(self):
        return max(self._rows)


def load_table(source, indicator, sex, data_dir=None):
    if source not in VALID_INDICATORS:
        raise ValueError(f"source must be one of {sorted(VALID_INDICATORS)}")
    if indicator not in VALID_INDICATORS[source]:
        raise ValueError(f"{indicator!r} is not valid for {source}")
    path = Path(data_dir or DATA_DIR) / source / f"{indicator}_{normalize_sex(sex)}.csv"
    if not path.exists():
        raise FileNotFoundError(
            f"{path} not found. Download the WHO table and run "
            "scripts/convert_who_excel.py (see ml/README.md)."
        )
    rows = {}
    with open(path, newline="", encoding="utf-8") as f:
        for r in csv.DictReader(f):
            key = round(float(r["key"]), 1)
            rows[key] = (float(r["L"]), float(r["M"]), float(r["S"]))
    if not rows:
        raise ValueError(f"{path} has no rows")
    return LMSTable(rows)
