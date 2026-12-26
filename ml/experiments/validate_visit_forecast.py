"""Evaluate a frozen model on independently supplied pairs without fitting."""
import argparse
import json
from pathlib import Path

import pandas as pd

from balmitr_ml.visit_forecast import read_model
from experiments.train_visit_forecast import paired_inputs, performance, replay_scores


def evaluate(data, digest, development, independent):
    model = read_model(data, digest)
    X, y, keys = paired_inputs(independent)
    _, baseline, known = paired_inputs(development)
    if set(keys).intersection(known):
        raise ValueError("Overlapping child keys. Use a disjoint cohort and consistent pseudonyms.")
    scores = replay_scores(model, X)
    return dict(version=model["version"], sha256=digest, children=keys.nunique(), pairs=len(y),
                **performance(y, scores), constant_brier=float(((y - baseline.mean()) ** 2).mean()))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("model", "development", "independent"):
        parser.add_argument("--" + name, type=Path, required=True)
    parser.add_argument("--sha256", required=True)
    args = parser.parse_args()
    paths = (args.model, args.development, args.independent)
    if any(path.resolve().is_relative_to(Path(__file__).resolve().parents[2]) for path in paths):
        parser.error("Keep all inputs outside Git")
    with args.model.open("rb") as stream:
        payload = stream.read(4097)
    from experiments.starr_forecast import prepare
    cohorts = [prepare(path)[0] if path.is_dir() else pd.read_csv(path, dtype={"child_key": str})
               for path in paths[1:]]
    print(json.dumps(evaluate(payload, args.sha256, *cohorts), indent=2, allow_nan=False))
