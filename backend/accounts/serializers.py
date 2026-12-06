from rest_framework import serializers


class CurrentUserSerializer(serializers.Serializer):
    id = serializers.IntegerField()
    role = serializers.CharField(allow_blank=True)
    is_superuser = serializers.BooleanField()


class LogoutSerializer(serializers.Serializer):
    refresh = serializers.CharField(write_only=True, trim_whitespace=True)


class FirebaseExchangeSerializer(serializers.Serializer):
    id_token = serializers.CharField(write_only=True, max_length=16384, trim_whitespace=True)


class FirebasePendingSerializer(serializers.Serializer):
    status = serializers.CharField()
    request_id = serializers.UUIDField()


class FirebaseTokenPairSerializer(serializers.Serializer):
    access = serializers.CharField()
    refresh = serializers.CharField()
