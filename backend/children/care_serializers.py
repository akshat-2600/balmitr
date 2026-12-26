from django.utils import timezone
from rest_framework import serializers
from rest_framework.exceptions import APIException

from .care_service import valid_transition
from .models import FollowUpTask, HomeVisit, Intervention, Referral

REFERRAL_STATUSES = Referral.Status.choices


class Conflict(APIException):
    status_code = 409
    default_detail = "Record changed or identifier already used. Refresh before retrying."


class CareSerializer(serializers.ModelSerializer):
    id = serializers.UUIDField(required=False)
    child_id = serializers.UUIDField()
    version = serializers.IntegerField(min_value=1, required=False)

    class Meta:
        fields = ("id", "child_id", "version", "created_at", "updated_at")
        read_only_fields = ("created_at", "updated_at")

    def to_internal_value(self, data):
        if hasattr(data, "keys"):
            allowed = {key for key, field in self.fields.items() if not field.read_only}
            if self.instance is None:
                allowed.discard("version")
            else:
                allowed -= {"id", "child_id"}
            rejected = set(data) - allowed
            if rejected:
                raise serializers.ValidationError({
                    field: ["Unexpected or immutable field."] for field in sorted(rejected)
                })
        return super().to_internal_value(data)

    def validate(self, attrs):
        if self.instance is not None:
            if "version" not in attrs or len(attrs) < 2:
                raise serializers.ValidationError("Supply version and at least one update.")
            if attrs.pop("version") != self.instance.version:
                raise Conflict()
        child = self.context["child"]
        for field in ("due_on", "completed_on", "visited_on", "occurred_on"):
            day = attrs.get(field)
            if day and (day < child.date_of_birth or (field != "due_on" and day > timezone.localdate())):
                raise serializers.ValidationError({field: "Invalid date for this child."})
        return attrs


class TaskSerializer(CareSerializer):
    class Meta(CareSerializer.Meta):
        model = FollowUpTask
        fields = CareSerializer.Meta.fields + ("reason", "due_on", "completed_on", "rules_version", "provisional")
        read_only_fields = CareSerializer.Meta.read_only_fields + ("rules_version", "provisional")

    def validate(self, attrs):
        attrs = super().validate(attrs)
        if self.instance and self.instance.completed_on:
            raise serializers.ValidationError("Completed tasks are locked.")
        if self.instance and self.instance.source_key and set(attrs) != {"completed_on"}:
            raise serializers.ValidationError("Only completion can be recorded for an automatic task.")
        return attrs


class VisitSerializer(CareSerializer):
    class Meta(CareSerializer.Meta):
        model = HomeVisit
        fields = CareSerializer.Meta.fields + ("visited_on", "observations", "counselling", "notes")


class InterventionSerializer(CareSerializer):
    class Meta(CareSerializer.Meta):
        model = Intervention
        fields = CareSerializer.Meta.fields + ("occurred_on", "description")


class ReferralSerializer(CareSerializer):
    class Meta(CareSerializer.Meta):
        model = Referral
        fields = CareSerializer.Meta.fields + ("reason", "destination", "status")

    def validate(self, attrs):
        attrs = super().validate(attrs)
        if self.instance is None:
            if attrs.get("status", "created") != "created":
                raise serializers.ValidationError({"status": "New referrals must start as created."})
        elif self.instance.status == "closed":
            raise serializers.ValidationError("Closed referrals are locked.")
        elif "status" in attrs and not valid_transition(self.instance.status, attrs["status"]):
            raise serializers.ValidationError({"status": "Invalid referral transition."})
        return attrs


class OutcomeSerializer(serializers.Serializer):
    status = serializers.CharField()
    before = serializers.DateField(allow_null=True)
    after = serializers.DateField(allow_null=True)
    z_change = serializers.DictField(child=serializers.FloatField(), allow_null=True)
    days_between = serializers.IntegerField(required=False)


class CareQuery(serializers.Serializer):
    child_id = serializers.UUIDField(required=False)
    centre_id = serializers.UUIDField(required=False)


class TaskQuery(CareQuery):
    bucket = serializers.ChoiceField(choices=("due", "overdue", "upcoming", "completed"), required=False)
