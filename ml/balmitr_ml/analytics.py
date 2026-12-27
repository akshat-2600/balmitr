"""Descriptive centre indicators. Never infer causation from paired observations."""
from collections import Counter, defaultdict
from math import isfinite
from statistics import fmean

from .config import classify_haz, classify_waz, classify_whz, is_implausible


def ratio(n, total):
    return {"count": n, "total": total, "percent": round(n * 100 / total, 2) if total else None}


def valid_z(visit, key):
    result = visit.get("result") or {}
    if not isinstance(result, dict) or result.get("ok") is not True:
        return None
    if visit["oedema"] and key in ("waz", "whz"):
        return None
    indicators = result.get("indicators")
    item = indicators.get(key) if isinstance(indicators, dict) else None
    z = item.get("z") if isinstance(item, dict) else None
    if type(z) not in (int, float) or not isfinite(z) or is_implausible(key, z):
        return None
    if any(w.get("indicator") == key and w.get("code") == "IMPLAUSIBLE_VALUE"
           for w in (result.get("warnings") or []) if isinstance(w, dict)):
        return None
    return z


def paired_change(pairs):
    changes = [end - start for start, end in pairs]
    return {"pairs": len(changes), "mean_waz_change": round(fmean(changes), 3) if changes else None}


def quality(visits):
    digits = Counter()
    flagged = 0
    for visit in visits:
        result = visit.get("result")
        if not isinstance(result, dict):
            result = {}
        indicators = result.get("indicators")
        unusual = any(
            type(z) in (float, int) and (not isfinite(z) or is_implausible(key, z))
            for key in ("waz", "haz", "whz")
            if isinstance(indicators, dict) and isinstance(indicators.get(key), dict)
            for z in [indicators[key].get("z")]
        )
        if unusual or any(isinstance(w, dict) and w.get("code") == "IMPLAUSIBLE_VALUE"
                          for w in (result.get("warnings") or [])):
            flagged += 1
        digits[int(round(visit["weight"] * 10)) % 10] += 1
    common = max(digits.values(), default=0)
    return {"visits": len(visits), "implausible": flagged,
            "digit_preference": len(visits) >= 20 and common * 2 >= len(visits)}


def aggregate(registered, visits, interventions):
    # Collapse repeat observations on one date by the server's stable tie-breaker.
    history = defaultdict(dict)
    for visit in sorted(visits, key=lambda v: (v["day"], v["order"])):
        history[visit["child"]][visit["day"]] = visit
    latest = [next(reversed(days.values())) for days in history.values()]
    result = {"coverage": ratio(len(latest), registered), "quality": quality(visits)}
    # The growth engine classifies before rounding the displayed score to 3 decimals.
    result["oedema"] = sum(bool(row["oedema"]) for row in latest)
    for key, classify, moderate, severe in [
        ("waz", classify_waz, "moderately_underweight", "severely_underweight"),
        ("haz", classify_haz, "stunted", "severely_stunted"),
        ("whz", classify_whz, "MAM", "SAM"),
    ]:
        counts = Counter()
        for row in latest:
            z = valid_z(row, key)
            if z is None:
                continue
            status = row["result"]["indicators"][key].get("status")
            counts[status or classify(z)] += 1
        total = sum(counts.values())
        result[key] = {**ratio(counts[moderate] + counts[severe], total), "severe": counts[severe]}
        if key == "whz":
            result["overweight"] = ratio(counts["overweight"] + counts["obese"], total)
            result["obese"] = counts["obese"]
    cohort, outcomes = [], []
    for child, days in history.items():
        points = [(day, z) for day, row in days.items() if (z := valid_z(row, "waz")) is not None]
        if len(points) < 2:
            continue
        cohort.append((points[0][1], points[-1][1]))
        event = interventions.get(child)
        if event and points[0][0] < event < points[-1][0]:
            before = [z for day, z in points if day < event][-1]
            outcomes.append((before, points[-1][1]))
    result["trend"] = paired_change(cohort)
    result["interventions"] = dict(paired_change(outcomes), children=len(interventions))
    return result
