"""Export the checked-in reference tables for provisional offline calculations."""
import argparse
import csv
import json
from decimal import Decimal
from pathlib import Path

from balmitr_ml._version import REFERENCE_VERSION
from balmitr_ml.lms import lms_zscore
from balmitr_ml.reference import DATA_DIR, VALID_INDICATORS

SCALE = 100000


def integer(text, scale):
    value = Decimal(text) * scale
    if not value.is_finite() or value != int(value) or abs(value) > 2147483647:
        raise ValueError("Invalid or lossy LMS input")
    return int(value)


def export(data_dir=DATA_DIR):
    tables = {}
    vectors = []
    for source in sorted(VALID_INDICATORS):
        for indicator in sorted(VALID_INDICATORS[source]):
            for sex in ("boys", "girls"):
                name = f"{source}/{indicator}_{sex}"
                unit = "mm" if indicator in ("wfh", "wfl") else ("days" if source == "who2006" else "months")
                values = []
                start = None
                with (Path(data_dir) / f"{name}.csv").open(encoding="utf-8", newline="") as stream:
                    for row in csv.DictReader(stream):
                        key = integer(row["key"], 10 if unit == "mm" else 1)
                        if start is None:
                            start = key
                        if key != start + len(values) // 3:
                            raise ValueError(f"Missing or duplicate key in {name}")
                        triple = [integer(row[col], SCALE) for col in ("L", "M", "S")]
                        if min(triple[1:]) <= 0:
                            raise ValueError(f"Invalid M or S in {name}")
                        values.extend(triple)
                if not values:
                    raise ValueError(f"Empty table {name}")
                tails = indicator not in ("lhfa", "hfa")
                tables[name] = dict(unit=unit, start=start, tails=tails, lms=values)
                count = len(values) // 3
                for index, factor in ((0, 50), (count // 2, 100), (count - 1, 150)):
                    triple = [n / SCALE for n in values[index * 3:index * 3 + 3]]
                    x = values[index * 3 + 1] * factor / (100 * SCALE)
                    z = lms_zscore(x, *triple, adjust_tails=tails)
                    vectors.append(dict(table=name, key=start + index, x=x, z=round(z, 8)))
    return (dict(schema=1, reference=REFERENCE_VERSION, provisional=True, scale=SCALE, tables=tables),
            dict(schema=1, tolerance=0.000001, cases=vectors))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    for name, data in zip(("lms.json", "lms_vectors.json"), export()):
        path = args.out / name
        if args.check:
            if json.loads(path.read_text(encoding="utf-8")) != data:
                raise SystemExit(f"Asset mismatch: {name}")
            print(f"Verified {name}")
        else:
            args.out.mkdir(parents=True, exist_ok=True)
            path.write_text(json.dumps(data, separators=(",", ":"), allow_nan=False) + "\n", encoding="utf-8")
            print(f"Exported {name}")


if __name__ == "__main__":
    main()
