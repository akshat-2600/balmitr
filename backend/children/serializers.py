"""Validation and representations for centre-scoped registration."""
from datetime import date
from collections.abc import Mapping

from django.utils import timezone
from rest_framework import serializers
from drf_spectacular.utils import extend_schema_field

from .models import Child


class StrictInputSerializer(serializers.Serializer):
    def to_internal_value(self, data):
        if isinstance(data, Mapping):
            unknown = set(data) - set(self.fields)
            if unknown:
                raise serializers.ValidationError({field: "Unexpected field." for field in sorted(unknown)})
        return super().to_internal_value(data)


class GuardianInputSerializer(StrictInputSerializer):
    name = serializers.CharField(max_length=200, trim_whitespace=True)
    contact = serializers.CharField(max_length=200, required=False, allow_blank=True, trim_whitespace=True)
    locality = serializers.CharField(max_length=200, required=False, allow_blank=True, trim_whitespace=True)
    relationship = serializers.CharField(max_length=100, required=False, allow_blank=True, trim_whitespace=True)


class ConsentInputSerializer(StrictInputSerializer):
    # An assertion in a request does not prove consent or authorise processing.
    status = serializers.ChoiceField(choices=("pending", "recorded", "withdrawn"))
    notice_version = serializers.CharField(max_length=64, required=False, allow_blank=False, trim_whitespace=True)

    def validate(self, attrs):
        if attrs["status"] == "recorded" and not attrs.get("notice_version"):
            raise serializers.ValidationError({"notice_version": "A notice version is required when consent is recorded."})
        return attrs


class ChildRegistrationInputSerializer(StrictInputSerializer):
    """Input shape for later authorised orchestration; deliberately cannot save."""
    client_uuid = serializers.UUIDField()
    name = serializers.CharField(max_length=200, trim_whitespace=True)
    date_of_birth = serializers.DateField()
    sex = serializers.ChoiceField(choices=Child.Sex.choices)
    guardian = GuardianInputSerializer()
    consent = ConsentInputSerializer()

    def validate_date_of_birth(self, value):
        today = timezone.localdate()
        if value > today:
            raise serializers.ValidationError("Date of birth cannot be in the future.")
        try:
            cutoff = today.replace(year=today.year - 6)
        except ValueError:  # 29 February six years before a non-leap year
            cutoff = date(today.year - 6, 2, 28)
        if value < cutoff:
            raise serializers.ValidationError("Child must be at most 72 months old.")
        return value


class ChildUpdateSerializer(ChildRegistrationInputSerializer):
    version = serializers.IntegerField(required=False, min_value=1)


class ChildCreateSerializer(ChildRegistrationInputSerializer):
    centre_id = serializers.UUIDField()


class GuardianOutputSerializer(serializers.Serializer):
    name = serializers.CharField()
    contact = serializers.CharField(allow_blank=True)
    locality = serializers.CharField(allow_blank=True)
    relationship = serializers.CharField(allow_blank=True)


class ChildOutputSerializer(serializers.Serializer):
    id = serializers.UUIDField()
    client_uuid = serializers.UUIDField()
    centre_id = serializers.UUIDField()
    name = serializers.CharField()
    date_of_birth = serializers.DateField()
    sex = serializers.CharField()
    version = serializers.IntegerField()
    guardian = serializers.SerializerMethodField()
    consent = serializers.SerializerMethodField()

    @extend_schema_field(GuardianOutputSerializer(allow_null=True))
    def get_guardian(self, obj):
        link = obj.guardian_links.select_related("guardian").order_by("id").first()
        if link is None:
            return None
        return {"name": link.guardian.name, "contact": link.guardian.contact,
                "locality": link.guardian.locality, "relationship": link.relationship}

    @extend_schema_field(serializers.DictField())
    def get_consent(self, obj):
        return {"status": obj.consent_status, "notice_version": obj.consent_notice_version,
                "recorded_at": obj.consent_recorded_at}


class ConsentEventSerializer(serializers.Serializer):
    status = serializers.CharField()
    notice_version = serializers.CharField(allow_blank=True)
    actor_id = serializers.IntegerField()
    recorded_at = serializers.DateTimeField()


class ChildTombstoneSerializer(serializers.Serializer):
    client_uuid = serializers.UUIDField()
    deleted_at = serializers.DateTimeField()


class ChildTombstonePageSerializer(serializers.Serializer):
    results = ChildTombstoneSerializer(many=True)
    next_after = serializers.UUIDField(allow_null=True)
