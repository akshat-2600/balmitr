"""Authenticated Android installation registration. Never echo FCM tokens."""
from hashlib import sha256

from django.db import IntegrityError, transaction
from drf_spectacular.utils import extend_schema
from rest_framework import serializers
from rest_framework.exceptions import PermissionDenied
from rest_framework.permissions import IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView

from .models import DeviceToken, User


class DeviceRegistrationSerializer(serializers.Serializer):
    token = serializers.RegexField(r"\A[!-~]{1,4096}\Z", trim_whitespace=False, write_only=True)

    def validate(self, attrs):
        if set(self.initial_data) != {"token"} or not isinstance(self.initial_data["token"], str):
            raise serializers.ValidationError("Supply only the registration token as text.")
        return attrs


class DeviceView(APIView):
    permission_classes = [IsAuthenticated]
    serializer_class = DeviceRegistrationSerializer

    @extend_schema(responses={204: None})
    def put(self, request, installation_id):
        if not request.user.is_active or request.user.role != User.Role.AWW:
            raise PermissionDenied()
        serializer = self.serializer_class(data=request.data)
        serializer.is_valid(raise_exception=True)
        token = serializer.validated_data["token"]
        digest = sha256(token.encode()).hexdigest()
        try:
            with transaction.atomic():
                device = DeviceToken.objects.select_for_update().filter(pk=installation_id).first()
                if device is None:
                    DeviceToken.objects.create(installation_id=installation_id, user=request.user,
                                               token=token, token_digest=digest)
                else:
                    if device.user_id != request.user.pk:
                        # Account switch on the same installation requires possession of its token.
                        if device.token_digest != digest:
                            return Response(status=409)
                        device.user = request.user
                        device.last_reminder_on = None
                    device.token = token
                    device.token_digest = digest
                    device.save()
        except IntegrityError:
            return Response(status=409)
        return Response(status=204)

    @extend_schema(request=None, responses={204: None})
    def delete(self, request, installation_id):
        DeviceToken.objects.filter(pk=installation_id, user=request.user).delete()
        return Response(status=204)
