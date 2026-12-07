"""Transactional measurement writes. The caller must first authorise the child."""
from django.db import IntegrityError, transaction
from django.utils import timezone
from rest_framework.exceptions import APIException, NotFound, ValidationError

from accounts.models import AuditEvent
from .models import Child, Measurement


class VersionConflict(APIException):
    status_code = 409
    default_detail = "The measurement has changed. Refresh before editing."
    default_code = "version_conflict"


def pending_growth_assessment(measurement):
    """Week 5 call site; no assessment is calculated or persisted yet."""
    return None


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
