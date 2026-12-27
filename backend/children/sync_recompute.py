"""Refresh server-derived results inside the sync item's transaction."""
from django.conf import settings
from rest_framework.exceptions import APIException, ValidationError

from .meal_service import load_context
from .measurement_services import pending_growth_assessment
from .models import Child, Measurement, RiskAssessment
from .recommendation_service import RecommendationUnavailable
from .risk_service import RiskUnavailable, eligible_children, risk_for


class RecomputeUnavailable(APIException):
    status_code = 503
    default_detail = "Server recalculation unavailable."


def refresh_growth(child):
    """Keep historical assessments immutable when a child's inputs change."""
    visits = child.measurements.select_for_update().filter(deleted_at__isnull=True).prefetch_related("assessments")
    for visit in visits:
        if visit.measurement_date < child.date_of_birth:
            raise ValidationError("Date of birth cannot follow a recorded measurement.")
        if not settings.GROWTH_ASSESSMENT_ENABLED:
            continue
        previous = next((a for a in visit.assessments.all() if a.measurement_version == visit.version), None)
        if previous:
            if (previous.child_date_of_birth == child.date_of_birth and previous.child_sex == child.sex
                    and previous.measurement_date == visit.measurement_date):
                continue
            # A new input snapshot needs a distinct (measurement, version).
            visit.version += 1
        visit.save(update_fields=["version", "updated_at"])
        pending_growth_assessment(visit)


def recompute(record, actor):
    if not isinstance(record, (Child, Measurement)):
        return None
    child = record if isinstance(record, Child) else record.child
    if child.deleted_at or child.consent_status != "recorded" or not child.consent_recorded_at:
        RiskAssessment.objects.filter(child=child).delete()
        return {"status": "purge"}
    if isinstance(record, Child):
        refresh_growth(child)
    if not settings.GROWTH_ASSESSMENT_ENABLED:
        return {"status": "disabled"}
    snapshot = eligible_children().get(pk=child.pk)
    if not snapshot.risk_visits:
        RiskAssessment.objects.filter(child=child).delete()
        return {"status": "no_measurements"}
    risk = "disabled"
    if getattr(settings, "RISK_PREVIEW_ENABLED", False):
        try:
            risk_for(snapshot, persist=True)
            risk = "refreshed"
        except RiskUnavailable as exc:
            raise RecomputeUnavailable() from exc
    # Do not infer a diet or reuse allergy answers from a previous assessment.
    try:
        load_context(snapshot, actor)
        meals = "confirmation_required"
    except RecommendationUnavailable:
        meals = "unavailable"
    return {"status": "processed", "risk": risk, "recommendations": meals}
