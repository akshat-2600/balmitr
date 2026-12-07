"""Adapter to the separately maintained growth package and its reference data."""
import hashlib
import math
from functools import lru_cache


class GrowthUnavailable(Exception):
    """The engine or required reference data cannot safely be used."""


def assess_measurement(measurement):
    """Prepare the engine input. The caller owns authorization and persistence."""
    try:
        from balmitr_ml import assess_growth
        from balmitr_ml.reference import DATA_DIR, VALID_INDICATORS, normalize_sex
        result = assess_growth({
            "sex": measurement.child.sex, "date_of_birth": measurement.child.date_of_birth,
            "measurement_date": measurement.measurement_date, "weight_kg": float(measurement.weight_kg),
            "length_height_cm": float(measurement.length_height_cm), "position": measurement.position,
            "oedema": measurement.oedema,
            "muac_mm": float(measurement.muac_mm) if measurement.muac_mm is not None else None,
        })
        if not isinstance(result, dict) or not isinstance(result.get("ok"), bool):
            raise GrowthUnavailable("Unexpected engine response")
        if result["ok"]:
            indicators = result["indicators"]
            mapping = {"waz": "wfa", "haz": "lhfa" if indicators["haz"]["reference"] == "who2006" else "hfa",
                       "baz": "bfa", "whz": indicators["whz"]["table"]}
            checksums = {}
            sex = normalize_sex(measurement.child.sex)
            for key, name in mapping.items():
                source = indicators[key]["reference"]
                if source is None and name is None:
                    continue
                if source not in VALID_INDICATORS or name not in VALID_INDICATORS[source]:
                    raise GrowthUnavailable("Unexpected reference metadata")
                path = DATA_DIR / source / f"{name}_{sex}.csv"
                checksums[name] = hashlib.sha256(path.read_bytes()).hexdigest()
            result["reference_checksums"] = checksums
        return result
    except (ImportError, OSError, ValueError, TypeError, ArithmeticError, KeyError) as exc:
        raise GrowthUnavailable("Growth engine is unavailable") from exc


@lru_cache(maxsize=8)
def _reference(indicator, sex):
    from balmitr_ml import REFERENCE_VERSION, __version__
    from balmitr_ml.reference import DATA_DIR, load_table, normalize_sex

    canonical_sex = normalize_sex(sex)
    path = DATA_DIR / "who2006" / f"{indicator}_{canonical_sex}.csv"
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    return load_table("who2006", indicator, sex), digest, REFERENCE_VERSION, __version__


def reference_curves(indicator, sex, page, page_size=100):
    """Return a bounded page of -3 to +3 SD curves from installed 2006 LMS rows."""
    try:
        from balmitr_ml.lms import value_at_sd
        table, digest, reference_version, engine_version = _reference(indicator, sex)
        scale = 10 if indicator in ("wfl", "wfh") else 1
        start, end = round(table.min_key() * scale), round(table.max_key() * scale)
        total = end - start + 1
        first = (page - 1) * page_size
        points = []
        for index in range(first, min(first + page_size, total)):
            x = (start + index) / scale
            lms = table.get(x)
            if lms is None or not all(math.isfinite(v) for v in lms) or lms[1] <= 0 or lms[2] <= 0:
                raise GrowthUnavailable("Invalid or incomplete reference table")
            values = [value_at_sd(z, *lms) for z in range(-3, 4)]
            if not all(math.isfinite(v) and v > 0 for v in values):
                raise GrowthUnavailable("Invalid reference curve")
            points.append({"x": x, "sd": {str(z): round(value, 5) for z, value in zip(range(-3, 4), values)}})
        return {
            "source": "who2006", "indicator": indicator, "sex": sex,
            "reference_version": reference_version, "engine_version": engine_version,
            "table_sha256": digest, "verification_status": "independent_review_pending",
            "x_unit": "cm" if scale == 10 else "days", "y_unit": "cm" if indicator == "lhfa" else "kg",
            "page": page, "page_size": page_size, "total": total,
            "next_page": page + 1 if first + page_size < total else None, "points": points,
        }
    except (ImportError, OSError, ValueError, TypeError, ArithmeticError) as exc:
        raise GrowthUnavailable("Growth reference data is unavailable") from exc
