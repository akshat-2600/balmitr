import uuid
from decimal import Decimal

from django.conf import settings
from django.core.exceptions import ValidationError
from django.core.validators import MinValueValidator
from django.db import models
from django.utils import timezone


class Child(models.Model):
    class Sex(models.TextChoices):
        FEMALE = "F", "Female"
        MALE = "M", "Male"

    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    client_uuid = models.UUIDField(unique=True, default=uuid.uuid4, editable=False)
    centre = models.ForeignKey("centres.Centre", on_delete=models.PROTECT, related_name="children")
    name = models.CharField(max_length=200)
    date_of_birth = models.DateField()
    sex = models.CharField(max_length=1, choices=Sex.choices)
    consent_status = models.CharField(max_length=32, default="pending")
    consent_notice_version = models.CharField(max_length=64, blank=True)
    consent_recorded_at = models.DateTimeField(null=True, blank=True)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)
    created_by = models.ForeignKey(settings.AUTH_USER_MODEL, null=True, blank=True, on_delete=models.PROTECT, related_name="children_created")
    updated_by = models.ForeignKey(settings.AUTH_USER_MODEL, null=True, blank=True, on_delete=models.PROTECT, related_name="children_updated")
    version = models.PositiveIntegerField(default=1)
    deleted_at = models.DateTimeField(null=True, blank=True)

    class Meta:
        indexes = [
            models.Index(fields=["centre", "deleted_at", "name", "id"], name="child_centre_list_idx"),
            models.Index(fields=["centre", "updated_at", "id"], name="child_centre_sync_idx"),
        ]

    def clean(self):
        super().clean()
        if self.date_of_birth and self.date_of_birth > timezone.localdate():
            raise ValidationError({"date_of_birth": "Date of birth cannot be in the future."})

    def __str__(self):
        return str(self.pk)


class Guardian(models.Model):
    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    name = models.CharField(max_length=200)
    contact = models.CharField(max_length=200, blank=True)
    locality = models.CharField(max_length=200, blank=True)
    children = models.ManyToManyField(Child, through="GuardianChild", related_name="guardians")

    def __str__(self):
        return str(self.pk)


class GuardianChild(models.Model):
    guardian = models.ForeignKey(Guardian, on_delete=models.PROTECT, related_name="child_links")
    child = models.ForeignKey(Child, on_delete=models.PROTECT, related_name="guardian_links")
    relationship = models.CharField(max_length=100, blank=True)
    access_active = models.BooleanField(default=False)

    class Meta:
        constraints = [models.UniqueConstraint(fields=["guardian", "child"], name="unique_guardian_child")]


class CaregiverAccess(models.Model):
    link = models.OneToOneField(GuardianChild, on_delete=models.CASCADE)
    recipient = models.ForeignKey(settings.AUTH_USER_MODEL, on_delete=models.CASCADE)
    issued_by = models.ForeignKey(settings.AUTH_USER_MODEL, on_delete=models.PROTECT,
                                  related_name="issued_caregiver_access")
    digest = models.CharField(max_length=64, unique=True, null=True, editable=False)
    expires_at = models.DateTimeField()
    redeemed_at = models.DateTimeField(null=True, editable=False)


class ConsentEvent(models.Model):
    """Staff-reported consent changes; entries are not independent verification."""
    child = models.ForeignKey(Child, on_delete=models.PROTECT, related_name="consent_events")
    status = models.CharField(max_length=32)
    notice_version = models.CharField(max_length=64, blank=True)
    actor = models.ForeignKey(settings.AUTH_USER_MODEL, on_delete=models.PROTECT, related_name="consent_events")
    recorded_at = models.DateTimeField(auto_now_add=True)


class Measurement(models.Model):
    class Position(models.TextChoices):
        LYING = "lying", "Lying"
        STANDING = "standing", "Standing"

    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    client_uuid = models.UUIDField(unique=True, default=uuid.uuid4, editable=False)
    child = models.ForeignKey(Child, on_delete=models.PROTECT, related_name="measurements")
    measurement_date = models.DateField()
    weight_kg = models.DecimalField(max_digits=6, decimal_places=2, validators=[MinValueValidator(Decimal("0.01"))])
    length_height_cm = models.DecimalField(max_digits=6, decimal_places=2, validators=[MinValueValidator(Decimal("0.01"))])
    position = models.CharField(max_length=8, choices=Position.choices)
    oedema = models.BooleanField()
    muac_mm = models.DecimalField(max_digits=6, decimal_places=2, null=True, blank=True, validators=[MinValueValidator(Decimal("0.01"))])
    measured_by = models.ForeignKey(settings.AUTH_USER_MODEL, on_delete=models.PROTECT, related_name="measurements_recorded")
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)
    created_by = models.ForeignKey(settings.AUTH_USER_MODEL, null=True, blank=True, on_delete=models.PROTECT, related_name="measurements_created")
    updated_by = models.ForeignKey(settings.AUTH_USER_MODEL, null=True, blank=True, on_delete=models.PROTECT, related_name="measurements_updated")
    version = models.PositiveIntegerField(default=1)
    deleted_at = models.DateTimeField(null=True, blank=True)

    class Meta:
        indexes = [
            models.Index(fields=["child", "measurement_date", "id"], name="measurement_history_idx"),
            models.Index(fields=["updated_at", "id"], name="measurement_delta_idx"),
        ]
        constraints = [
            models.CheckConstraint(condition=models.Q(weight_kg__gt=0), name="measurement_weight_positive"),
            models.CheckConstraint(condition=models.Q(length_height_cm__gt=0), name="measurement_height_positive"),
            models.CheckConstraint(condition=models.Q(muac_mm__isnull=True) | models.Q(muac_mm__gt=0), name="measurement_muac_positive"),
        ]

    def clean(self):
        super().clean()
        errors = {}
        if self.measurement_date:
            if self.measurement_date > timezone.localdate():
                errors["measurement_date"] = "Measurement date cannot be in the future."
            elif self.child_id and self.measurement_date < self.child.date_of_birth:
                errors["measurement_date"] = "Measurement date cannot be before birth."
        if errors:
            raise ValidationError(errors)


class GrowthAssessment(models.Model):
    """Versioned engine output tied to the exact measurement and child inputs."""
    measurement = models.ForeignKey(Measurement, on_delete=models.PROTECT, related_name="assessments")
    measurement_version = models.PositiveIntegerField()
    measurement_date = models.DateField()
    child_date_of_birth = models.DateField()
    child_sex = models.CharField(max_length=1, choices=Child.Sex.choices)
    engine_version = models.CharField(max_length=64)
    reference_version = models.CharField(max_length=64)
    result = models.JSONField()
    assessed_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        constraints = [models.UniqueConstraint(fields=["measurement", "measurement_version"], name="unique_measurement_assessment_version")]


class RecommendationFeedback(models.Model):
    """One rating per issued result. Do not store preferences or child details."""
    receipt = models.UUIDField(primary_key=True, editable=False)
    rules_version = models.CharField(max_length=64)
    helpful = models.BooleanField()
    updated_at = models.DateTimeField(auto_now=True)


class RiskAssessment(models.Model):
    """Latest materialized result. Only reusable against the same input snapshot."""
    child = models.OneToOneField(Child, primary_key=True, on_delete=models.CASCADE)
    fingerprint = models.CharField(max_length=64)
    level = models.CharField(max_length=12)
    score = models.PositiveIntegerField()
    method = models.CharField(max_length=12)
    model_version = models.CharField(max_length=64)
    explanation = models.JSONField()
    assessed_at = models.DateTimeField(auto_now=True)


class CareRecord(models.Model):
    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    child = models.ForeignKey(Child, on_delete=models.PROTECT)
    created_by = models.ForeignKey(settings.AUTH_USER_MODEL, null=True, on_delete=models.PROTECT)
    version = models.PositiveIntegerField(default=1)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)
    deleted_at = models.DateTimeField(null=True, blank=True)

    @property
    def client_uuid(self):
        # Week 9 clients already allocate the primary UUID before uploading.
        return self.pk

    class Meta:
        abstract = True
        indexes = [models.Index(fields=["updated_at", "id"], name="%(class)s_delta_idx")]


class FollowUpTask(CareRecord):
    due_on = models.DateField(db_index=True)
    completed_on = models.DateField(null=True, blank=True)
    reason = models.CharField(max_length=300)
    source_key = models.CharField(max_length=64, unique=True, null=True, editable=False)
    rules_version = models.CharField(max_length=64, blank=True)
    provisional = models.BooleanField(default=False)


    class Meta(CareRecord.Meta):
        indexes = CareRecord.Meta.indexes + [
            models.Index(fields=["child", "deleted_at", "due_on"], name="task_analytics_idx")]


class HomeVisit(CareRecord):
    visited_on = models.DateField()
    observations = models.CharField(max_length=1000)
    counselling = models.CharField(max_length=1000)
    notes = models.CharField(max_length=1000, blank=True)


class Intervention(CareRecord):
    occurred_on = models.DateField()
    description = models.CharField(max_length=1000)


    class Meta(CareRecord.Meta):
        indexes = CareRecord.Meta.indexes + [
            models.Index(fields=["child", "deleted_at", "occurred_on"], name="event_analytics_idx")]


class Referral(CareRecord):
    class Status(models.TextChoices):
        CREATED = "created"
        REFERRED = "referred"
        ATTENDED = "attended"
        CLOSED = "closed"

    reason = models.CharField(max_length=300)
    destination = models.CharField(max_length=200)
    status = models.CharField(max_length=10, choices=Status.choices, default=Status.CREATED)


    class Meta(CareRecord.Meta):
        indexes = CareRecord.Meta.indexes + [
            models.Index(fields=["child", "deleted_at", "created_at"], name="referral_analytics_idx")]


class ReportJob(models.Model):
    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    owner = models.ForeignKey(settings.AUTH_USER_MODEL, on_delete=models.CASCADE)
    centre = models.ForeignKey("centres.Centre", on_delete=models.CASCADE)
    child = models.ForeignKey(Child, null=True, on_delete=models.CASCADE)
    month = models.CharField(max_length=7)
    state = models.CharField(max_length=12, default="queued")
    expires_at = models.DateTimeField(db_index=True)
    fingerprint = models.CharField(max_length=64, blank=True)
    document = models.BinaryField(null=True)


class SyncReceipt(models.Model):
    """No raw requests, personal fields or provider errors in the replay ledger."""
    actor = models.ForeignKey(settings.AUTH_USER_MODEL, on_delete=models.PROTECT)
    operation_id = models.UUIDField()
    fingerprint = models.CharField(max_length=64)
    outcome = models.JSONField()
    created_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        constraints = [
            models.UniqueConstraint(fields=["actor", "operation_id"], name="unique_actor_sync_op"),
        ]
