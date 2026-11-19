"""Check our LMS math against the numbers WHO published in the same Excel file.

The WHO expanded z-score tables contain L, M, S and also the measurement at
-3, -2, -1, 0, +1, +2, +3 SD (columns like SD3neg, SD2neg, ..., SD3).
We recompute those SD values from L, M, S with our formula and compare.
This uses WHO's own numbers, not numbers we made up.

Usage (from the ml/ folder):
    python scripts/check_against_who_sd_columns.py wfa-boys-zscore-expanded-tables.xlsx
    python scripts/check_against_who_sd_columns.py FILE.xlsx --tol 0.01
"""
import argparse
import sys
from pathlib import Path

import pandas as pd

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from balmitr_ml.lms import value_at_sd  # noqa: E402

SD_COLUMNS = {-3: "sd3neg", -2: "sd2neg", -1: "sd1neg", 0: "sd0", 1: "sd1", 2: "sd2", 3: "sd3"}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("xlsx")
    ap.add_argument("--tol", type=float, default=0.005, help="largest allowed difference")
    args = ap.parse_args()

    df = pd.read_excel(args.xlsx)
    cols = {str(c).strip().lower(): c for c in df.columns}
    print("Columns found:", list(df.columns))
    for needed in ("l", "m", "s"):
        if needed not in cols:
            sys.exit(f"Column {needed.upper()} not found")
    found = {k: cols[name] for k, name in SD_COLUMNS.items() if name in cols}
    if not found:
        sys.exit("No SD columns (SD3neg ... SD3) found, so this check cannot run on this file.")

    worst = 0.0
    bad = 0
    total = 0
    for _, row in df.iterrows():
        L, M, S = float(row[cols["l"]]), float(row[cols["m"]]), float(row[cols["s"]])
        for k, col in found.items():
            if pd.isna(row[col]):
                continue
            ours = value_at_sd(k, L, M, S)
            diff = abs(ours - float(row[col]))
            total += 1
            worst = max(worst, diff)
            if diff > args.tol:
                bad += 1
                if bad <= 10:
                    print(f"MISMATCH key={row.iloc[0]} SD={k}: WHO={row[col]} ours={ours:.4f} diff={diff:.4f}")
    print(f"Compared {total} values. Largest difference: {worst:.5f}. Over tolerance: {bad}")
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
