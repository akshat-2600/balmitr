"""Measurement API validation and representations; no clinical calculations."""
from datetime import date
from decimal import Decimal

from drf_spectacular.utils import extend_schema_field
from rest_framework import serializers

from .models import Measurement
from .serializers import StrictInputSerializer


class StrictBooleanField(serializers.BooleanField):
    def to_internal_value(self, data):
        if not isinstance(data, bool):
            self.fail("invalid", input=data)
        return super().to_internal_value(data)


class MeasurementInputSerializer(StrictInputSerializer):
    client_uuid = serializers.UUIDField()
    measurement_date = serializers.DateField()
    weight_kg = serializers.DecimalField(max_digits=6, decimal_places=2, min_value=Decimal("0.01"))
    length_height_cm = serializers.DecimalField(max_digits=6, decimal_places=2, min_value=Decimal("0.01"))
    position = serializers.ChoiceField(choices=Measurement.Position.choices)
    oedema = StrictBooleanField()
    muac_mm = serializers.DecimalField(max_digits=6, decimal_places=2, min_value=Decimal("0.01"), allow_null=True, required=False, default=None)

    def validate_measurement_date(self, value):
        from django.utils import timezone
        child = self.context["child"]
        if value < child.date_of_birth:
            raise serializers.ValidationError("Measurement date cannot be before birth.")
        if value > timezone.localdate():
            raise serializers.ValidationError("Measurement date cannot be in the future.")
        return value


class MeasurementUpdateSerializer(MeasurementInputSerializer):
    version = serializers.IntegerField(min_value=1)


class MeasurementOutputSerializer(serializers.ModelSerializer):
    child_id = serializers.UUIDField(read_only=True)
    assessment = serializers.SerializerMethodField()
    method_warning = serializers.SerializerMethodField()

    class Meta:
        model = Measurement
        fields = ("id", "client_uuid", "child_id", "measurement_date", "weight_kg", "length_height_cm",
                  "position", "oedema", "muac_mm", "version", "assessment", "method_warning", "created_at", "updated_at")

    @staticmethod
    @extend_schema_field(serializers.JSONField(allow_null=True))
    def get_assessment(obj):
        return None

    @staticmethod
    @extend_schema_field(serializers.CharField(allow_null=True))
    def get_method_warning(obj):
        born = obj.child.date_of_birth
        try:
            second_birthday = born.replace(year=born.year + 2)
        except ValueError:
            second_birthday = date(born.year + 2, 2, 28)
        expected = "lying" if obj.measurement_date < second_birthday else "standing"
        return "position_differs_from_age_guidance" if obj.position != expected else None


class MeasurementPageSerializer(serializers.Serializer):
    count = serializers.IntegerField()
    next = serializers.URLField(allow_null=True)
    previous = serializers.URLField(allow_null=True)
    results = MeasurementOutputSerializer(many=True)
