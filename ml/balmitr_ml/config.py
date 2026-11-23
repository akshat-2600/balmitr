"""Loads cut-offs from config/thresholds.json and turns z-scores into status labels."""
import json
from functools import lru_cache
from pathlib import Path

CONFIG_PATH = Path(__file__).parent / "config" / "thresholds.json"


@lru_cache(maxsize=4)
def load_thresholds(path=CONFIG_PATH):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def classify_waz(z, thresholds=None):
    """z >= -2 normal; -3 <= z < -2 moderately_underweight; z < -3 severely_underweight."""
    t = (thresholds or load_thresholds())["waz"]
    if z < t["severe"]:
        return "severely_underweight"
    if z < t["underweight"]:
        return "moderately_underweight"
    return "normal"


def classify_haz(z, thresholds=None):
    """z >= -2 normal; -3 <= z < -2 stunted; z < -3 severely_stunted."""
    t = (thresholds or load_thresholds())["haz"]
    if z < t["severe"]:
        return "severely_stunted"
    if z < t["stunted"]:
        return "stunted"
    return "normal"


def classify_whz(z, oedema=False, thresholds=None):
    """Weight-for-length/height status.

    oedema (swelling of both feet) -> SAM, whatever the z-score.
    z < -3 SAM; -3 <= z < -2 MAM; z > +3 obese; z > +2 overweight; otherwise normal.
    Returns None if there is no z-score and no oedema.
    """
    if oedema:
        return "SAM"
    if z is None:
        return None
    t = (thresholds or load_thresholds())["whz"]
    if z < t["sam"]:
        return "SAM"
    if z < t["mam"]:
        return "MAM"
    if z > t["obese"]:
        return "obese"
    if z > t["overweight"]:
        return "overweight"
    return "normal"


def classify_baz(z, thresholds=None):
    """BMI-for-age is shown for information only (spec 04, section 5)."""
    return "info"


def is_implausible(indicator, z, thresholds=None):
    """True if z is outside the WHO limits for a biologically plausible value."""
    low, high = (thresholds or load_thresholds())["implausible_z"][indicator]
    return z < low or z > high


def measurement_config(thresholds=None):
    return (thresholds or load_thresholds())["measurement"]
