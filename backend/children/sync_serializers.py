from rest_framework import serializers

from .models import Child, FollowUpTask, HomeVisit, Intervention, Measurement, Referral
from .serializers import StrictInputSerializer

RESOURCES = {
    "child": Child, "measurement": Measurement, "follow_up_task": FollowUpTask,
    "home_visit": HomeVisit, "intervention": Intervention, "referral": Referral,
}


class WireUUID(serializers.UUIDField):
    def to_internal_value(self, data):
        if not isinstance(data, str):
            self.fail("invalid", value=data)
        return super().to_internal_value(data)


class SyncBatch(StrictInputSerializer):
    centre_id = WireUUID()
    # Item validation belongs inside the loop, so one bad operation cannot reject its siblings.
    operations = serializers.ListField(allow_empty=False, max_length=50)


class SyncOperation(StrictInputSerializer):
    operation_id = WireUUID()
    entity_type = serializers.ChoiceField(choices=tuple(RESOURCES))
    entity_client_uuid = WireUUID()
    operation_type = serializers.ChoiceField(choices=("CREATE", "UPDATE", "DELETE"))
    payload_version = serializers.IntegerField(min_value=1, max_value=1)
    base_server_version = serializers.IntegerField(min_value=1, required=False)
    child_id = WireUUID(required=False)
    payload = serializers.DictField()

    def validate(self, attrs):
        for field in ("base_server_version", "payload_version"):
            if field in attrs and type(self.initial_data[field]) is not int:
                raise serializers.ValidationError("Expected an integer version.")
        if ("child_id" in attrs) != (attrs["entity_type"] != "child"):
            raise serializers.ValidationError("Supply the parent ID only for dependent records.")
        if ("base_server_version" in attrs) != (attrs["operation_type"] != "CREATE"):
            raise serializers.ValidationError("Only edits and deletions require a base version.")
        if attrs["operation_type"] == "DELETE" and attrs["payload"]:
            raise serializers.ValidationError("Deletion payload must be empty.")
        if {"id", "version", "client_uuid", "child_id", "centre_id"} & attrs["payload"].keys():
            raise serializers.ValidationError("Identity fields belong in the envelope.")
        return attrs


class SyncQuery(StrictInputSerializer):
    centre_id = WireUUID()
    entity_type = serializers.ChoiceField(choices=tuple(RESOURCES))
    updated_since = serializers.DateTimeField(required=False)
    cursor = serializers.CharField(required=False, max_length=1024)
    limit = serializers.IntegerField(min_value=1, max_value=200, default=100)

    def validate(self, attrs):
        if "cursor" in attrs and "updated_since" in attrs:
            raise serializers.ValidationError("Use a cursor or updated_since.")
        return attrs


class SyncBatchResponse(serializers.Serializer):
    results = serializers.ListField(child=serializers.DictField())


class SyncPageResponse(serializers.Serializer):
    changes = serializers.ListField(child=serializers.DictField())
    next_cursor = serializers.CharField(allow_null=True)
    watermark = serializers.DateTimeField(allow_null=True)
