"""Scoped history serialization and descriptive, non-diagnostic trend queries."""
from drf_spectacular.utils import extend_schema_field
from rest_framework import serializers

from .models import GrowthAssessment, Measurement


class AssessmentHistorySerializer(serializers.ModelSerializer):
    measurement_id = serializers.UUIDField(read_only=True)
    is_current = serializers.SerializerMethodField()
    review_status = serializers.SerializerMethodField()

    class Meta:
        model = GrowthAssessment
        fields = ("id", "measurement_id", "measurement_date", "measurement_version", "engine_version",
                  "reference_version", "result", "assessed_at", "is_current", "review_status")

    @extend_schema_field(serializers.BooleanField())
    def get_is_current(self, obj):
        child = obj.measurement.child
        return (obj.measurement_version == obj.measurement.version and
                obj.child_date_of_birth == child.date_of_birth and obj.child_sex == child.sex)

    @extend_schema_field(serializers.CharField())
    def get_review_status(self, obj):
        return "clinical_review_pending"


class AssessmentHistoryPageSerializer(serializers.Serializer):
    count = serializers.IntegerField()
    next = serializers.URLField(allow_null=True)
    previous = serializers.URLField(allow_null=True)
    results = AssessmentHistorySerializer(many=True)


def descriptive_trend(child):
    rows = list(Measurement.objects.filter(child=child, deleted_at__isnull=True)
                .order_by("-measurement_date", "-created_at", "id")[:2])
    if len(rows) < 2 or rows[0].measurement_date == rows[1].measurement_date:
        return {"status": "insufficient_data", "previous_date": None, "latest_date": None,
                "weight_change_kg": None, "length_height_change_cm": None, "same_method": None}
    latest, previous = rows
    same_method = latest.position == previous.position
    return {"status": "available", "previous_date": previous.measurement_date.isoformat(),
            "latest_date": latest.measurement_date.isoformat(),
            "weight_change_kg": str(latest.weight_kg - previous.weight_kg),
            "length_height_change_cm": str(latest.length_height_cm - previous.length_height_cm) if same_method else None,
            "same_method": same_method}


class TrendSerializer(serializers.Serializer):
    status = serializers.CharField()
    previous_date = serializers.DateField(allow_null=True)
    latest_date = serializers.DateField(allow_null=True)
    weight_change_kg = serializers.DecimalField(max_digits=7, decimal_places=2, allow_null=True)
    length_height_change_cm = serializers.DecimalField(max_digits=7, decimal_places=2, allow_null=True)
    same_method = serializers.BooleanField(allow_null=True)
