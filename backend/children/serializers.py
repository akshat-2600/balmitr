"""Validation components only; no public routes until centre scoping exists."""
from datetime import date
from collections.abc import Mapping

from django.utils import timezone
from rest_framework import serializers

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
    status = serializers.ChoiceField(choices=("pending", "recorded"))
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
