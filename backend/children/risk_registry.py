"""Offline shadow evaluation only. Never load a user-supplied pickle or path."""
import json
import math
import subprocess
import sys
from dataclasses import dataclass
from pathlib import Path


@dataclass(frozen=True)
class Artifact:
    version: str
    path: Path
    sha256: str


# Entries require a code-reviewed absolute path and digest for a trusted joblib
# pipeline accepting ordered [waz, haz, whz] and returning a screening level.
REGISTRY: dict[str, Artifact] = {}


def shadow_level(version, history):
    artifact = REGISTRY.get(version)
    if not artifact or artifact.version != version or not history:
        return "unavailable"
    try:
        indicators = history[-1][1]["indicators"]
        features = [indicators[key]["z"] for key in ("waz", "haz", "whz")]
        if not all(type(value) in (float, int) and math.isfinite(value) for value in features):
            return "unavailable"
        completed = subprocess.run(
            [sys.executable, "-I", str(Path(__file__).with_name("risk_worker.py")),
             str(artifact.path), artifact.sha256],
            input=json.dumps(features, allow_nan=False), text=True, capture_output=True,
            timeout=2, check=True)
        level = completed.stdout.strip()
        return level if level in ("high", "watch", "low") else "unavailable"
    except (IndexError, KeyError, TypeError, ValueError, OverflowError, OSError, subprocess.SubprocessError):
        return "unavailable"
