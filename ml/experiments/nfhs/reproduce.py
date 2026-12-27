"""Replay the existing seeded offline screening experiment in a private directory."""
import argparse
import hashlib
from importlib.metadata import PackageNotFoundError, version
import json
import os
from pathlib import Path
import platform
import sys


def training_versions():
    """Pin the training stack and any installed date/time support libraries."""
    required = ("numpy", "pandas", "scikit-learn", "scipy", "joblib", "threadpoolctl")
    versions = {name: version(name) for name in required}
    # Pandas and dateutil dependencies vary across platforms and releases.
    for name in ("python-dateutil", "six", "tzdata", "pytz"):
        try:
            versions[name] = version(name)
        except PackageNotFoundError:
            continue
    return versions


def fingerprint(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--kr", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--target", choices=("stunted", "underweight", "wasted"), default="stunted")
    parser.add_argument("--replay", type=Path, help="Prior private manifest to verify before fitting")
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[3]
    if any(path.resolve().is_relative_to(root) for path in (args.kr, args.out)):
        parser.error("Keep survey inputs and outputs outside the repository")
    for key in ("OMP_NUM_THREADS", "OPENBLAS_NUM_THREADS", "MKL_NUM_THREADS", "LOKY_MAX_CPU_COUNT"):
        os.environ[key] = "1"
    folder = Path(__file__).parent
    manifest = {
        "survey_sha256": fingerprint(args.kr),
        "python": sys.version, "platform": platform.platform(),
        "packages": training_versions(),
        "sources": {p.name: fingerprint(p) for p in sorted(folder.glob("*.py"))},
        "target": args.target, "seed": 42, "folds": 5, "bootstrap": 200,
    }
    if args.replay and json.loads(args.replay.read_text(encoding="utf-8")) != manifest:
        parser.error("Dataset, source, settings or environment differs from the supplied manifest")
    args.out.mkdir(mode=0o700, parents=True, exist_ok=False)
    (args.out / "manifest.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
    pins = [f"{k}=={v}" for k, v in manifest["packages"].items()]
    (args.out / "training.txt").write_text("\n".join(pins) + "\n", encoding="utf-8")
    from .train_screening_model import main as train

    train(["--kr", str(args.kr), "--target", args.target, "--folds", "5", "--n-boot", "200",
           "--out", str(args.out / "summary.md")])


if __name__ == "__main__":
    main()
