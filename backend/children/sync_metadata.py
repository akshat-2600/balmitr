"""Metadata only. Payloads must be loaded again through authorized querysets."""
from dataclasses import dataclass
from datetime import datetime
from uuid import UUID

from django.db.models import Q
from django.utils import timezone
from rest_framework.exceptions import APIException, ValidationError

from accounts.permissions import scoped_centres
from centres.models import Centre
from .care_service import visible_children
from .models import Child, FollowUpTask, HomeVisit, Intervention, Measurement, Referral


class Conflict(APIException):
    status_code = 409
    default_detail = "Record changed or identifier already used. Refresh before retrying."


def require_version(record, base_version):
    """Call after authorization and select_for_update, inside the write transaction."""
    if type(base_version) is not int or base_version < 1:
        raise ValidationError("A positive base version is required.")
    if record.deleted_at is not None or record.version != base_version:
        raise Conflict()


@dataclass(frozen=True)
class Cursor:
    updated_at: datetime
    id: UUID


@dataclass(frozen=True)
class Change:
    id: UUID
    client_uuid: UUID
    version: int
    updated_at: datetime
    deleted_at: datetime | None
    purge: bool


def _aware(value):
    return isinstance(value, datetime) and timezone.is_aware(value)


def delta_query(model, *, user, centre_id, updated_since, until, after=None):
    """One centre and entity stream, inclusive replay boundary, exclusive page cursor."""
    if not isinstance(centre_id, UUID):
        raise ValidationError("A centre UUID is required.")
    if not _aware(updated_since) or not _aware(until) or updated_since > until:
        raise ValidationError("Invalid sync window.")
    fields = ["id", "version", "updated_at", "deleted_at"]
    if model is Child:
        centres = scoped_centres(user, Centre.objects.filter(pk=centre_id, deleted_at__isnull=True))
        rows = Child.objects.filter(centre__in=centres)
        fields.extend(["client_uuid", "consent_status", "consent_recorded_at"])
    elif model in (Measurement, FollowUpTask, HomeVisit, Intervention, Referral):
        parents = visible_children(user).filter(centre_id=centre_id)
        rows = model.objects.filter(child__in=parents)
        if model is Measurement:
            fields.append("client_uuid")
    else:
        raise ValidationError("Unsupported sync resource.")
    rows = rows.filter(updated_at__gte=updated_since, updated_at__lte=until)
    if after is not None:
        if (not isinstance(after, Cursor) or not isinstance(after.id, UUID)
                or not _aware(after.updated_at) or not updated_since <= after.updated_at <= until):
            raise ValidationError("Invalid sync cursor.")
        rows = rows.filter(Q(updated_at__gt=after.updated_at) |
                           Q(updated_at=after.updated_at, pk__gt=after.id))
    return rows.only(*fields).order_by("updated_at", "id")


def delta_page(model, *, limit=100, **scope):
    if type(limit) is not int or not 1 <= limit <= 200:
        raise ValidationError("Page size must be between 1 and 200.")
    rows = list(delta_query(model, **scope)[:limit + 1])
    changes = []
    for row in rows[:limit]:
        purge = row.deleted_at is not None or (
            model is Child and (row.consent_status != "recorded" or row.consent_recorded_at is None)
        )
        changes.append(Change(row.pk, row.client_uuid, row.version, row.updated_at, row.deleted_at, purge))
    cursor = Cursor(changes[-1].updated_at, changes[-1].id) if len(rows) > limit else None
    return changes, cursor
