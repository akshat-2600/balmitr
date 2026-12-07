"""Transactional measurement writes. The caller must first authorise the child."""
import json

from django.conf import settings
from django.db import IntegrityError, transaction
from django.utils import timezone
from rest_framework.exceptions import APIException, NotFound, ValidationError

from accounts.models import AuditEvent
from .growth_service import GrowthUnavailable, assess_measurement
from .models import Child, GrowthAssessment, Measurement


class VersionConflict(APIException):
    status_code = 409
    default_detail = "The measurement has changed. Refresh before editing."
    default_code = "version_conflict"


class AssessmentUnavailable(APIException):
    status_code = 503
    default_detail = "Growth assessment is unavailable; the measurement was not saved."
    default_code = "assessment_unavailable"


def pending_growth_assessment(measurement):
    """Persist a provisional engine result atomically when explicitly enabled."""
    if not settings.GROWTH_ASSESSMENT_ENABLED:
        return None
    try:
        result = assess_measurement(measurement)
        if result.get("ok") is not True:
            raise AssessmentUnavailable()
        engine = result.get("engine_version")
        reference = result.get("reference_version")
        if not isinstance(engine, str) or not 0 < len(engine) <= 64 or not isinstance(reference, str) or not 0 < len(reference) <= 64:
            raise AssessmentUnavailable()
        json.dumps(result, allow_nan=False)
    except (GrowthUnavailable, TypeError, ValueError) as exc:
        raise AssessmentUnavailable() from exc
    return GrowthAssessment.objects.create(
        measurement=measurement, measurement_version=measurement.version, measurement_date=measurement.measurement_date,
        child_date_of_birth=measurement.child.date_of_birth, child_sex=measurement.child.sex,
        engine_version=engine, reference_version=reference, result=result,
    )


def check_same_day(child, measurement_date, exclude_id=None):
    existing = Measurement.objects.filter(child=child, measurement_date=measurement_date, deleted_at__isnull=True)
    if exclude_id is not None:
        existing = existing.exclude(pk=exclude_id)
    if existing.exists():
        raise ValidationError({"measurement_date": "A measurement already exists for this date; review the existing record."})


def record_measurement(*, child, actor, data, request_id=None):
    try:
        with transaction.atomic():
            child = Child.objects.select_for_update().get(pk=child.pk, deleted_at__isnull=True)
            if child.consent_status != "recorded":
                raise ValidationError({"consent": "Recorded consent is required."})
            existing = Measurement.objects.filter(client_uuid=data["client_uuid"]).first()
            if existing:
                fields = ("measurement_date", "weight_kg", "length_height_cm", "position", "oedema", "muac_mm")
                if existing.child_id == child.pk and existing.deleted_at is None and all(getattr(existing, f) == data[f] for f in fields):
                    return existing, False
                raise ValidationError({"client_uuid": "Operation ID is unavailable."})
            check_same_day(child, data["measurement_date"])
            measurement = Measurement.objects.create(child=child, measured_by=actor, created_by=actor, updated_by=actor, **data)
            pending_growth_assessment(measurement)
            AuditEvent.objects.create(actor=actor, entity_type="measurement", entity_id=measurement.pk, action="create", request_id=request_id)
            return measurement, True
    except Child.DoesNotExist as exc:
        raise NotFound() from exc
    except IntegrityError as exc:
        raise ValidationError({"client_uuid": "Operation ID is unavailable."}) from exc


@transaction.atomic
def edit_measurement(*, measurement, actor, data, request_id=None):
    try:
        child = Child.objects.select_for_update().get(pk=measurement.child_id, deleted_at__isnull=True)
        item = Measurement.objects.select_for_update().get(pk=measurement.pk, child=child, deleted_at__isnull=True)
    except (Child.DoesNotExist, Measurement.DoesNotExist) as exc:
        raise NotFound() from exc
    if child.consent_status != "recorded":
        raise ValidationError({"consent": "Recorded consent is required."})
    if data["client_uuid"] != item.client_uuid:
        raise ValidationError({"client_uuid": "The operation ID cannot be changed."})
    if data["version"] != item.version:
        raise VersionConflict()
    check_same_day(child, data["measurement_date"], exclude_id=item.pk)
    for field in ("measurement_date", "weight_kg", "length_height_cm", "position", "oedema", "muac_mm"):
        setattr(item, field, data[field])
    item.updated_by = actor
    item.version += 1
    item.save()
    pending_growth_assessment(item)
    AuditEvent.objects.create(actor=actor, entity_type="measurement", entity_id=item.pk, action="update", request_id=request_id)
    return item


@transaction.atomic
def delete_measurement(*, measurement, actor, request_id=None):
    try:
        child = Child.objects.select_for_update().get(pk=measurement.child_id, deleted_at__isnull=True)
        item = Measurement.objects.select_for_update().get(pk=measurement.pk, child=child, deleted_at__isnull=True)
    except (Child.DoesNotExist, Measurement.DoesNotExist) as exc:
        raise NotFound() from exc
    item.deleted_at = timezone.now()
    item.updated_by = actor
    item.version += 1
    item.save(update_fields=["deleted_at", "updated_by", "updated_at", "version"])
    AuditEvent.objects.create(actor=actor, entity_type="measurement", entity_id=item.pk, action="delete", request_id=request_id)
