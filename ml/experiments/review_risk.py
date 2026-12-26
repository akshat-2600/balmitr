"""Compare independent blinded review labels to frozen rule outputs, in aggregate."""
import argparse
import csv
import json
from pathlib import Path

LEVELS = ("high", "watch", "low", "unknown")


def labels(path):
    results = {}
    with path.open(encoding="utf-8-sig", newline="") as stream:
        reader = csv.DictReader(stream)
        if reader.fieldnames != ["case_key", "level"]:
            raise ValueError("Expected case_key,level")
        for row in reader:
            key = (row["case_key"] or "").strip()
            if not key or key in results or row["level"] not in LEVELS or None in row:
                raise ValueError("Invalid or duplicate review row")
            results[key] = row["level"]
    return results


def compare(reference, actual):
    if not reference or reference.keys() != actual.keys():
        raise ValueError("Review and rule records must match one to one")
    matrix = {level: dict.fromkeys(LEVELS, 0) for level in LEVELS}
    for key, expected in reference.items():
        matrix[expected][actual[key]] += 1
    known = LEVELS[:3]
    positives = sum(matrix["high"].values())
    called_high = sum(matrix[level]["high"] for level in known)
    hits = matrix["high"]["high"]
    return dict(cases=len(reference), reference_by_prediction=matrix,
                reference_unknown=sum(matrix["unknown"].values()),
                prediction_unknown=sum(matrix[level]["unknown"] for level in LEVELS),
                high_sensitivity=hits / positives if positives else None,
                high_precision_known_reference=hits / called_high if called_high else None,
                disagreements=sum(actual[key] != expected for key, expected in reference.items()),
                missed_high=sum(matrix["high"][key] for key in LEVELS if key != "high"),
                status="Independent interpretation required")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reference", required=True, type=Path)
    parser.add_argument("--predictions", required=True, type=Path)
    args = parser.parse_args()
    if args.reference.samefile(args.predictions):
        parser.error("Provide independent files")
    print(json.dumps(compare(labels(args.reference), labels(args.predictions)), indent=2))
