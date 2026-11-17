"""Convert a WHO LMS Excel table to our CSV format (key,L,M,S).

Usage:
    python scripts/convert_who_excel.py INPUT.xlsx OUTPUT.csv

Example:
    python scripts/convert_who_excel.py wfa-boys-zscore-expanded-tables.xlsx \
        balmitr_ml/reference_data/who2006/wfa_boys.csv

The first column (Day, Month, Length, Height, Age ...) becomes `key`.
If your file has different column names, the script prints the columns it found.
"""
import sys
from pathlib import Path

import pandas as pd

KEY_NAMES = ["day", "month", "agemos", "age", "length", "height", "lenhei"]


def find_col(columns, names):
    lowered = {str(c).strip().lower(): c for c in columns}
    for n in names:
        if n in lowered:
            return lowered[n]
    return None


def convert(src, dst):
    df = pd.read_excel(src)
    print("Columns found:", list(df.columns))
    key_col = find_col(df.columns, KEY_NAMES) or df.columns[0]
    cols = {}
    for name in ("L", "M", "S"):
        c = find_col(df.columns, [name.lower()])
        if c is None:
            sys.exit(f"Could not find column {name}. Columns: {list(df.columns)}")
        cols[name] = c
    out = pd.DataFrame({
        "key": df[key_col],
        "L": df[cols["L"]],
        "M": df[cols["M"]],
        "S": df[cols["S"]],
    }).dropna()
    out = out.sort_values("key")
    Path(dst).parent.mkdir(parents=True, exist_ok=True)
    out.to_csv(dst, index=False)
    print(f"Wrote {len(out)} rows to {dst} (key column used: {key_col!r})")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    convert(sys.argv[1], sys.argv[2])
