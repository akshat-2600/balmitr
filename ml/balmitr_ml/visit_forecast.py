"""Experimental next-visit model. No clinical thresholds or priority updates."""
import hashlib
import json
import math

FEATURES = ["waz", "haz", "whz"]
VERSION = "weight-decrease-30-60d-logistic-v1"


def finite(value):
    return type(value) in (int, float) and math.isfinite(value)


def read_model(data, digest):
    if len(data) > 4096 or hashlib.sha256(data).hexdigest() != digest:
        raise ValueError("Model size or digest mismatch")
    model = json.loads(data)
    if not isinstance(model, dict) or model.get("version") != VERSION or model.get("features") != FEATURES:
        raise ValueError("Incompatible forecast contract")
    weights = model.get("weights")
    if (not isinstance(weights, list) or len(weights) != len(FEATURES)
            or not all(finite(w) for w in weights) or not finite(model.get("intercept"))):
        raise ValueError("Invalid forecast parameters")
    return model


def predict(model, assessment):
    if not isinstance(assessment, dict) or assessment.get("ok") is not True or assessment.get("warnings"):
        return None
    try:
        values = [assessment["indicators"][key]["z"] for key in FEATURES]
        if not all(finite(x) for x in values):
            return None
        logit = model["intercept"] + sum(x * w for x, w in zip(values, model["weights"], strict=True))
        if not math.isfinite(logit):
            return None
        scale = math.exp(-abs(logit))
        return (1 if logit >= 0 else scale) / (1 + scale)
    except (KeyError, TypeError, OverflowError):
        return None
