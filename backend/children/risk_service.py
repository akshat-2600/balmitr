"""Centre-scoped provisional results. GET never writes to the database."""
import hashlib
import json
import logging
from time import perf_counter

from django.conf import settings
from django.db.models import Prefetch

from .models import Child, Measurement, RiskAssessment
from .risk_registry import shadow_level

logger = logging.getLogger(__name__)


class RiskUnavailable(Exception):
    pass


def eligible_children():
    visits = Measurement.objects.filter(deleted_at__isnull=True).order_by(
        "measurement_date", "created_at", "pk").prefetch_related("assessments")
    return Child.objects.filter(
        deleted_at__isnull=True, centre__deleted_at__isnull=True,
        consent_status="recorded", consent_recorded_at__isnull=False,
    ).select_related("riskassessment").prefetch_related(
        Prefetch("measurements", queryset=visits, to_attr="risk_visits"))


def current_history(child):
    history = {}
    for visit in child.risk_visits:
        current = next((a.result for a in visit.assessments.all()
                        if a.measurement_version == visit.version and a.measurement_date == visit.measurement_date
                        and a.child_date_of_birth == child.date_of_birth and a.child_sex == child.sex), None)
        # Never silently substitute a prior result for an unassessed latest visit.
        history[visit.measurement_date.isoformat()] = current
    # Only the contiguous current suffix can inform a trend after edits.
    visits = []
    for day, result in history.items():
        if result is None:
            visits.clear()
        else:
            visits.append((day, result))
    return visits


def risk_for(child, *, persist=False, experiment=None):
    if not getattr(settings, "RISK_PREVIEW_ENABLED", False):
        raise RiskUnavailable
    started = perf_counter()
    history = current_history(child)
    try:
        from balmitr_ml import REFERENCE_VERSION, __version__
        from balmitr_ml.risk import load_risk_rules
        from balmitr_ml.risk_history import summarize_risk
        from balmitr_ml.trend import load_trend_rules

        inputs = ["history-v2", __version__, REFERENCE_VERSION, load_risk_rules(), load_trend_rules(), history]
        outcome = "cached"
        digest = hashlib.sha256(json.dumps(inputs, sort_keys=True).encode()).hexdigest()
        previous = getattr(child, "riskassessment", None)
        if previous and previous.fingerprint == digest and not persist and not experiment:
            result = {key: getattr(previous, key) for key in
                      ("level", "score", "method", "model_version", "explanation")}
        else:
            result = summarize_risk(history)
            shadow = shadow_level(experiment, history) if experiment and result["level"] != "unknown" else "off"
            outcome = shadow if shadow in ("off", "unavailable") else (
                "agree" if shadow == result["level"] else "disagree")
        logger.info("risk method=%s version=%s experimental_version=%s shadow=%s package=%s ms=%.2f",
                    result["method"], result["model_version"], experiment or "none", outcome,
                    __version__, (perf_counter() - started) * 1000)
    except (ImportError, OSError, ValueError, KeyError, TypeError, ArithmeticError) as exc:
        logger.warning("risk unavailable error=%s ms=%.2f", type(exc).__name__, (perf_counter() - started) * 1000)
        raise RiskUnavailable from exc
    if persist:
        RiskAssessment.objects.update_or_create(child=child, defaults=dict(result, fingerprint=digest))
    last = child.risk_visits[-1].measurement_date.isoformat() if child.risk_visits else None
    return dict(result, child_id=str(child.pk), centre_id=str(child.centre_id), name=child.name,
                last_measured=last, provisional=True)
