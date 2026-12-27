from django.utils.translation import get_language
from drf_spectacular.utils import extend_schema
from rest_framework import serializers
from rest_framework.permissions import BasePermission, IsAuthenticated
from rest_framework.response import Response
from rest_framework.throttling import ScopedRateThrottle
from rest_framework.views import APIView

from accounts.models import User
from .caregiver_service import manage_link, redeem, summaries
from .serializers import StrictInputSerializer


class RecipientInput(StrictInputSerializer):
    recipient = serializers.IntegerField(min_value=1, max_value=9223372036854775807)


class CodeInput(StrictInputSerializer):
    code = serializers.RegexField(r"^[0-9A-F]{16}$", max_length=16)


class FamilySummary(serializers.Serializer):
    name = serializers.CharField()
    months = serializers.IntegerField()
    next_visit = serializers.DateField(allow_null=True)
    growth = serializers.ListField(child=serializers.DictField())
    guidance = serializers.ListField(child=serializers.DictField())


class CaregiverOnly(BasePermission):
    def has_permission(self, request, view):
        u = request.user
        return bool(u.is_authenticated and u.is_active and u.role == User.Role.CAREGIVER
                    and not u.is_staff and not u.is_superuser)


class PrivateView(APIView):
    permission_classes = [CaregiverOnly]

    def finalize_response(self, request, response, *args, **kwargs):
        response = super().finalize_response(request, response, *args, **kwargs)
        response["Cache-Control"] = "private, no-store"
        return response


class LinkView(PrivateView):
    permission_classes = [IsAuthenticated]
    throttle_classes = [ScopedRateThrottle]
    throttle_scope = "caregiver_code"
    serializer_class = RecipientInput

    @extend_schema(responses={201: CodeInput})
    def post(self, request, child_id):
        data = RecipientInput(data=request.data)
        data.is_valid(raise_exception=True)
        return Response({"code": manage_link(request.user, child_id, data.validated_data["recipient"])}, status=201)

    @extend_schema(responses={204: None})
    def delete(self, request, child_id):
        manage_link(request.user, child_id)
        return Response(status=204)


class RedeemView(PrivateView):
    throttle_classes = [ScopedRateThrottle]
    throttle_scope = "caregiver_code"
    serializer_class = CodeInput

    @extend_schema(responses={200: dict})
    def post(self, request):
        data = CodeInput(data=request.data)
        data.is_valid(raise_exception=True)
        redeem(request.user, data.validated_data["code"])
        return Response({"detail": "लिंक जुड़ गया।" if get_language() == "hi" else "Link activated."})


class FamilyView(PrivateView):
    serializer_class = FamilySummary

    @extend_schema(responses=FamilySummary(many=True))
    def get(self, request):
        return Response(summaries(request.user))


class GuidanceView(PrivateView):
    serializer_class = FamilySummary
    @extend_schema(responses={200: dict})
    def get(self, request):
        return Response({"children": [row["guidance"] for row in summaries(request.user)]})
