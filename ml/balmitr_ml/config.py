"""Loads status cut-offs from config/thresholds.json and classifies z-scores."""
import json
from functools import lru_cache
from pathlib import Path

CONFIG_PATH = Path(__file__).parent / "config" / "thresholds.json"


@lru_cache(maxsize=4)
def load_thresholds(path=CONFIG_PATH):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def classify_waz(z, thresholds=None):
    """Weight-for-age status.

    z >= -2          -> normal
    -3 <= z < -2     -> moderately_underweight (MUW)
    z < -3           -> severely_underweight (SUW)
    """
    t = (thresholds or load_thresholds())["waz"]
    if z < t["severe"]:
        return "severely_underweight"
    if z < t["underweight"]:
        return "moderately_underweight"
    return "normal"


def is_implausible(indicator, z, thresholds=None):
    """True if z is outside the WHO limits for a biologically plausible value."""
    low, high = (thresholds or load_thresholds())["implausible_z"][indicator]
    return z < low or z > high
