import uuid

from django.contrib.auth.models import AbstractUser
from django.db import models


class User(AbstractUser):
    class Role(models.TextChoices):
        ADMIN = "admin", "Admin"
        SUPERVISOR = "supervisor", "Supervisor"
        AWW = "aww", "Anganwadi worker"
        CAREGIVER = "caregiver", "Caregiver"

    # No privileged default. Accounts must be assigned a role by an administrator.
    role = models.CharField(max_length=16, choices=Role.choices, blank=True)
    phone = models.CharField(max_length=32, blank=True)


class CentreAssignment(models.Model):
    user = models.ForeignKey(User, on_delete=models.PROTECT, related_name="centre_assignments")
    centre = models.ForeignKey("centres.Centre", on_delete=models.PROTECT, related_name="assignments")
    created_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        constraints = [models.UniqueConstraint(fields=["user", "centre"], name="unique_user_centre_assignment")]


class FirebaseIdentity(models.Model):
    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    uid_hash = models.CharField(max_length=64, unique=True)
    user = models.OneToOneField(User, on_delete=models.PROTECT, related_name="firebase_identity")
    created_at = models.DateTimeField(auto_now_add=True)


class AuditEvent(models.Model):
    """Metadata-only record of a successful, explicitly audited mutation."""
    actor = models.ForeignKey(User, on_delete=models.PROTECT, related_name="audit_events")
    entity_type = models.CharField(max_length=32)
    entity_id = models.UUIDField()
    action = models.CharField(max_length=16)
    request_id = models.UUIDField(null=True, blank=True)
    occurred_at = models.DateTimeField(auto_now_add=True)


class DeviceToken(models.Model):
    installation_id = models.UUIDField(primary_key=True)
    user = models.ForeignKey(User, on_delete=models.CASCADE, related_name="push_devices")
    token = models.CharField(max_length=4096, editable=False)
    token_digest = models.CharField(max_length=64, unique=True, editable=False)
    refreshed_at = models.DateTimeField(auto_now=True)
    last_reminder_on = models.DateField(null=True, editable=False)
