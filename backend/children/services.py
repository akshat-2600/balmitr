"""Registration persistence; callers must authorize the centre first."""
from django.db import IntegrityError, transaction
from django.utils import timezone
from rest_framework.exceptions import NotFound, ValidationError

from accounts.models import AuditEvent
from .models import Child, ConsentEvent, Guardian, GuardianChild
from .sync_metadata import require_version


def register_child(*, centre, actor, data, request_id=None):
    guardian_data = dict(data["guardian"])
    relationship = guardian_data.pop("relationship", "")
    consent = data["consent"]
    try:
        with transaction.atomic():
            # Names alone are never a duplicate identity. This is a review signal,
            # not a claim that two people are the same.
            if Child.objects.filter(
                centre=centre, deleted_at__isnull=True, name__iexact=data["name"],
                date_of_birth=data["date_of_birth"], sex=data["sex"],
                guardian_links__guardian__name__iexact=guardian_data["name"],
            ).exists():
                raise ValidationError({"detail": "Possible duplicate registration; review before saving."})
            child = Child.objects.create(
                centre=centre, created_by=actor, updated_by=actor,
                client_uuid=data["client_uuid"], name=data["name"],
                date_of_birth=data["date_of_birth"], sex=data["sex"],
                consent_status=consent["status"],
                consent_notice_version=consent.get("notice_version", ""),
                consent_recorded_at=timezone.now() if consent["status"] == "recorded" else None,
            )
            guardian = Guardian.objects.create(**guardian_data)
            GuardianChild.objects.create(child=child, guardian=guardian, relationship=relationship)
            ConsentEvent.objects.create(child=child, actor=actor, status=consent["status"],
                                        notice_version=consent.get("notice_version", ""))
            AuditEvent.objects.create(actor=actor, entity_type="child", entity_id=child.pk,
                                      action="create", request_id=request_id)
            return child
    except IntegrityError as exc:
        raise ValidationError({"detail": "Registration could not be saved; check the operation ID."}) from exc


@transaction.atomic
def update_child(*, child, actor, data, request_id=None):
    child = Child.objects.select_for_update().get(pk=child.pk)
    if child.deleted_at is not None:
        raise NotFound()
    if "version" in data:
        require_version(child, data["version"])
    if data["client_uuid"] != child.client_uuid:
        raise ValidationError({"client_uuid": "The operation ID cannot be changed."})
    consent = data["consent"]
    consent_changed = (consent["status"], consent.get("notice_version", "")) != (child.consent_status, child.consent_notice_version)
    guardian_data = dict(data["guardian"])
    relationship = guardian_data.pop("relationship", "")
    if Child.objects.filter(
        centre=child.centre, deleted_at__isnull=True, name__iexact=data["name"],
        date_of_birth=data["date_of_birth"], sex=data["sex"],
        guardian_links__guardian__name__iexact=guardian_data["name"],
    ).exclude(pk=child.pk).exists():
        raise ValidationError({"detail": "Possible duplicate registration; review before saving."})
    link = child.guardian_links.select_related("guardian").order_by("id").first()
    if link is None:
        raise ValidationError({"guardian": "Guardian link is unavailable."})
    # Do not silently change a guardian shared by another child's record.
    if link.guardian.child_links.exclude(pk=link.pk).exists():
        raise ValidationError({"guardian": "A shared guardian requires separate review."})
    if consent_changed or link.relationship != relationship or any(
            getattr(link.guardian, k) != v for k, v in guardian_data.items()):
        from .caregiver_service import revoke_all
        revoke_all(child)
    for field, value in guardian_data.items():
        setattr(link.guardian, field, value)
    link.guardian.save()
    link.relationship = relationship
    link.save(update_fields=["relationship"])
    for field in ("name", "date_of_birth", "sex"):
        setattr(child, field, data[field])
    child.updated_by = actor
    if consent_changed:
        ConsentEvent.objects.create(child=child, actor=actor, status=consent["status"],
                                    notice_version=consent.get("notice_version", ""))
        child.consent_status = consent["status"]
        child.consent_notice_version = consent.get("notice_version", "")
        child.consent_recorded_at = timezone.now()
    child.version += 1
    child.save()
    AuditEvent.objects.create(actor=actor, entity_type="child", entity_id=child.pk,
                              action="update", request_id=request_id)
    return child


@transaction.atomic
def soft_delete_child(*, child, actor, request_id=None):
    child = Child.objects.select_for_update().get(pk=child.pk)
    if child.deleted_at is not None:
        raise NotFound()
    from .caregiver_service import revoke_all
    revoke_all(child)
    child.deleted_at = timezone.now()
    child.updated_by = actor
    child.version += 1
    child.save(update_fields=["deleted_at", "updated_by", "updated_at", "version"])
    AuditEvent.objects.create(actor=actor, entity_type="child", entity_id=child.pk,
                              action="delete", request_id=request_id)
