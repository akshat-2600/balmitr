"""Offline research only. Dryad 10.5061/dryad.4j0zpc8jf, Ley & Walters."""
import argparse
import hashlib
import json
from datetime import date, timedelta
from pathlib import Path

import numpy as np
import pandas as pd

from balmitr_ml import assess_growth
from balmitr_ml.visit_forecast import FEATURES
from experiments.train_visit_forecast import train

KEY = ["anon_id", "sex", "agebabydays"]
ROOT = Path(__file__).resolve().parents[2]


def read_table(directory, kind):
    path = directory / f"starr_source_{kind}_data_jittered.txt"
    frame = pd.read_csv(path, sep="\t", dtype=str, encoding="utf-8-sig")
    frame.columns = frame.columns.str.strip().str.lower()
    value = "jit_weightkg" if kind == "weight" else "jit_heightcm"
    if not set(KEY + [value]).issubset(frame.columns):
        raise ValueError(f"Unexpected {kind} columns. Check the Dryad release.")
    frame = frame[KEY + [value]].copy()
    frame["anon_id"] = frame.anon_id.str.strip()
    frame["sex"] = frame.sex.str.strip().str.lower().map({"male": "M", "female": "F"})
    for col in ("agebabydays", value):
        frame[col] = pd.to_numeric(frame[col], errors="coerce")
    if (frame[KEY].isna().any().any() or frame.anon_id.eq("").any()
            or not frame.agebabydays.between(0, 1856).all() or (frame.agebabydays % 1 != 0).any()):
        raise ValueError(f"Invalid identifier, age or sex in {kind} file")
    # Preserve the date of an ambiguous visit so pairing cannot skip past it.
    frame.loc[frame.duplicated(KEY, keep=False), value] = np.nan
    return frame.drop_duplicates(KEY).sort_values(KEY)


def prepare(directory):
    weights = read_table(directory, "weight")
    heights = read_table(directory, "height")
    if pd.concat([weights, heights]).groupby("anon_id").sex.nunique().gt(1).any():
        raise ValueError("Inconsistent sex within source key")
    grouped = weights.groupby("anon_id")
    weights["next_weight_kg"] = grouped.jit_weightkg.shift(-1)
    weights["days_to_next"] = grouped.agebabydays.shift(-1) - weights.agebabydays
    visits = weights.merge(heights, how="left", on=KEY, validate="one_to_one")
    candidates = visits[visits.days_to_next.between(30, 60)]
    rows = []
    checks = []
    anchor = date(2000, 1, 1)  # Relative age only. No actual birth dates.
    for visit in candidates.itertuples():
        values = (visit.jit_weightkg, visit.next_weight_kg, visit.jit_heightcm)
        if not all(pd.notna(x) and np.isfinite(x) and x > 0 for x in values):
            continue
        age = int(visit.agebabydays)
        height = round(visit.jit_heightcm, 1)
        position = "lying" if age < 731 else "standing"
        result = assess_growth(dict(sex=visit.sex, date_of_birth=anchor,
                                    measurement_date=anchor + timedelta(days=age),
                                    weight_kg=visit.jit_weightkg, length_height_cm=height,
                                    position=position, oedema=False))
        if not result.get("ok") or result.get("warnings"):
            continue
        features = {key: result["indicators"][key]["z"] for key in FEATURES}
        if not all(v is not None and np.isfinite(v) for v in features.values()):
            continue
        rows.append(dict(child_key=visit.anon_id, **features, weight_kg=visit.jit_weightkg,
                         next_weight_kg=visit.next_weight_kg, days_to_next=int(visit.days_to_next)))
        checks.append(dict(sex=visit.sex.lower(), days=age, weight=visit.jit_weightkg,
                           length_cm=height, measure="L" if age < 731 else "H", **features))
    if not rows:
        raise ValueError("No usable linked pairs. Check same-day linkage, units and visit intervals.")
    pairs = pd.DataFrame(rows)
    change = pairs.next_weight_kg - pairs.weight_kg
    summary = dict(source="10.5061/dryad.4j0zpc8jf", weight_visits=len(weights),
                   window_pairs=len(candidates), usable_pairs=len(rows), children=pairs.child_key.nunique(),
                   decreases=int((change < 0).sum()), jitter_sensitive=int((change.abs() <= 0.15000001).sum()))
    return pairs, pd.DataFrame(checks), summary


def run(directory, output):
    if any(p.resolve().is_relative_to(ROOT) for p in (directory, output)):
        raise ValueError("Use private paths outside the repository")
    if output.exists():
        raise FileExistsError("Choose a new output folder")
    print("Linking consecutive visits and computing baseline scores", flush=True)
    pairs, checks, summary = prepare(directory)
    print(json.dumps(summary), flush=True)
    print("Fitting logistic regression and checking held-out predictions", flush=True)
    data, digest, metrics = train(pairs, uncertainty_kg=0.15)
    summary.update(metrics)
    summary["model_sha256"] = digest
    summary["input_sha256"] = {kind: hashlib.sha256(
        (directory / f"starr_source_{kind}_data_jittered.txt").read_bytes()).hexdigest()
        for kind in ("weight", "height")}
    output.mkdir(parents=True, exist_ok=False)
    (output / "forecast.json").write_bytes(data)
    checks.to_csv(output / "private_who_inputs.csv", index=False)
    report = json.dumps(summary, indent=2, allow_nan=False)
    (output / "aggregate.json").write_text(report, encoding="utf-8")
    print(report)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--directory", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    run(args.directory, args.out)
