"""Care access, scheduling and descriptive outcome comparisons."""
import hashlib

from django.db.models import F

from accounts.permissions import scoped_centres
from centres.models import Centre

from .models import Child, FollowUpTask, GrowthAssessment, Measurement, Referral


def visible_children(user):
    centres = scoped_centres(user, Centre.objects.filter(deleted_at__isnull=True))
    return Child.objects.filter(centre__in=centres, deleted_at__isnull=True,
                                consent_status="recorded", consent_recorded_at__isnull=False)


def valid_transition(previous, requested):
    return {Referral.Status.CREATED: Referral.Status.REFERRED,
            Referral.Status.REFERRED: Referral.Status.ATTENDED,
            Referral.Status.ATTENDED: Referral.Status.CLOSED}.get(previous) == requested


def schedule_follow_up(child, level, *, synthetic=False):
    """Called only by the atomic risk recomputation command for eligible children."""
    from balmitr_ml.follow_up import follow_up_plan

    if not child.risk_visits:
        return
    visit = child.risk_visits[-1]
    plan = follow_up_plan(level, visit.measurement_date, allow_provisional=synthetic)
    if plan["status"] != "scheduled":
        return
    key = f"{child.pk}:{visit.pk}:{visit.version}:{plan['rules_version']}"
    FollowUpTask.objects.get_or_create(
        source_key=hashlib.sha256(key.encode()).hexdigest(),
        defaults=dict(child=child, due_on=plan["due_on"], reason=f"Risk follow-up ({level})",
                      rules_version=plan["rules_version"], provisional=plan["provisional"]),
    )


def outcome(record):
    from balmitr_ml.follow_up import intervention_outcome

    child = record.child
    visits = Measurement.objects.filter(child=child, deleted_at__isnull=True)
    pair = []
    for visit in (
        visits.filter(measurement_date__lt=record.occurred_on).order_by(
            "-measurement_date", "-created_at", "-pk").first(),
        visits.filter(measurement_date__gt=record.occurred_on).order_by(
            "measurement_date", "-created_at", "-pk").first(),
    ):
        if visit:
            result = GrowthAssessment.objects.filter(
                measurement=visit, measurement__deleted_at__isnull=True,
                measurement_version=F("measurement__version"), measurement_date=visit.measurement_date,
                child_date_of_birth=child.date_of_birth, child_sex=child.sex,
            ).values_list("result", flat=True).first()
            pair.append((visit.measurement_date, result))
    return intervention_outcome(pair, record.occurred_on)
