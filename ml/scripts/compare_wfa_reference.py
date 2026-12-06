"""Compare all daily LMS rows in a downloaded WHO workbook with a project CSV.

The workbook must be downloaded separately from WHO; this script cannot verify
the workbook's origin. It reads data only and does not modify either file.
"""
import argparse
import csv
import hashlib
import math
from pathlib import Path

import pandas as pd


def compare(workbook, csv_path):
    frame = pd.read_excel(workbook)
    columns = {str(name).strip().lower(): name for name in frame.columns}
    if not all(name in columns for name in ("day", "l", "m", "s")):
        raise ValueError("Workbook must contain Day, L, M and S columns")
    official = {}
    for row in frame.to_dict("records"):
        values = [row[columns[name]] for name in ("day", "l", "m", "s")]
        if any(pd.isna(value) for value in values):
            raise ValueError("Workbook contains an incomplete LMS row")
        day = float(values[0])
        if not day.is_integer() or day in official:
            raise ValueError("Workbook contains a duplicate or non-integer day")
        official[int(day)] = tuple(float(value) for value in values[1:])
    local = {}
    with open(csv_path, encoding="utf-8", newline="") as stream:
        for row in csv.DictReader(stream):
            day = float(row["key"])
            if not day.is_integer() or day in local:
                raise ValueError("CSV contains a duplicate or non-integer day")
            local[int(day)] = tuple(float(row[key]) for key in ("L", "M", "S"))
    if not official or not local or any(not math.isfinite(v) for values in list(official.values()) + list(local.values()) for v in values):
        raise ValueError("Reference contains empty or non-finite values")
    missing = set(official) ^ set(local)
    differences = [(day, field) for day in official.keys() & local.keys()
                   for field, a, b in zip(("L", "M", "S"), official[day], local[day])
                   if not math.isclose(a, b, rel_tol=0, abs_tol=1e-10)]
    return len(official), sorted(missing), sorted(differences)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("workbook", type=Path)
    parser.add_argument("csv", type=Path)
    args = parser.parse_args()
    count, missing, differences = compare(args.workbook, args.csv)
    print("Workbook SHA-256:", hashlib.sha256(args.workbook.read_bytes()).hexdigest())
    print(f"WHO rows: {count}; missing days: {len(missing)}; LMS mismatches: {len(differences)}")
    if missing:
        print("First missing days:", missing[:10])
    if differences:
        print("First mismatches (day, field):", differences[:10])
    raise SystemExit(1 if missing or differences else 0)


if __name__ == "__main__":
    main()
