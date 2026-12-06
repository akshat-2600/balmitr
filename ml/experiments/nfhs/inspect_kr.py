"""Look inside the NFHS-5 Children's Recode (KR) file and check our variable names.

Run from the ml/ folder:
    python -m experiments.nfhs.inspect_kr --kr "E:/Balmitr/data/dhs/IAKR....DTA"

Prints: number of rows, which expected variables exist (with their DHS labels), and the most
common codes for coded variables. Compare with the DHS Recode Manual before trusting any code.
The data file stays OUTSIDE the repository.
"""
import argparse

import pandas as pd

from .dhs_vars import MISSING_FROM, load_kr, needed_columns

CODED = ["b4", "m18", "m4", "h11", "h22", "h31", "v025", "v106", "v190", "hw15"]


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--kr", required=True, help="path to the KR .dta file")
    args = ap.parse_args(argv)

    with pd.read_stata(args.kr, iterator=True, convert_categoricals=False) as reader:
        labels = {k.lower(): v for k, v in reader.variable_labels().items()}
    print(f"Variables in file: {len(labels)}")
    wanted = needed_columns() + ["hw15"]
    print("\nExpected variables:")
    for v in wanted:
        print(f"  {v:8s} {'FOUND  ' if v in labels else 'MISSING'}  {labels.get(v, '')}")

    df = load_kr(args.kr, wanted)
    print(f"\nRows: {len(df)}")
    for v in CODED:
        if v in df.columns:
            print(f"\n{v} ({labels.get(v, '')}):")
            print(df[v].value_counts(dropna=False).head(8).to_string())
    for v in ("hw70", "hw71", "hw72"):
        if v in df.columns:
            s = pd.to_numeric(df[v], errors="coerce")
            ok = s[s.abs() < MISSING_FROM]
            print(f"\n{v}: valid {len(ok)} of {len(s)}; min {ok.min()}, max {ok.max()} (values are z x 100)")


if __name__ == "__main__":
    main()
