from rest_framework import serializers

from accounts.models import CentreAssignment, User
from .models import Centre


class CentreSerializer(serializers.ModelSerializer):
    class Meta:
        model = Centre
        fields = ("id", "name", "code", "locality", "created_at", "updated_at")
        read_only_fields = ("id", "created_at", "updated_at")


class AssignmentSerializer(serializers.ModelSerializer):
    user_id = serializers.PrimaryKeyRelatedField(source="user", queryset=User.objects.filter(role=User.Role.AWW, is_active=True))
    centre_id = serializers.UUIDField(write_only=True)
    centre = serializers.UUIDField(source="centre_id", read_only=True)

    class Meta:
        model = CentreAssignment
        fields = ("id", "user_id", "centre_id", "centre", "created_at")
        read_only_fields = ("id", "created_at")
