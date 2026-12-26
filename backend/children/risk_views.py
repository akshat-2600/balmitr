import hashlib
import json

from django.conf import settings
from django.shortcuts import get_object_or_404
from drf_spectacular.utils import extend_schema
from rest_framework import serializers
from rest_framework.pagination import PageNumberPagination
from rest_framework.response import Response
from rest_framework.views import APIView

from accounts.permissions import scoped_centres
from centres.models import Centre
from .risk_service import RiskUnavailable, eligible_children, risk_for
from .views import ChildPermission

LEVELS = ("high", "watch", "unknown", "low")


class RiskQuery(serializers.Serializer):
    level = serializers.ChoiceField(choices=LEVELS, required=False)
    measured_before = serializers.DateField(required=False)
    page = serializers.IntegerField(min_value=1, required=False)


class RiskOutput(serializers.Serializer):
    child_id = serializers.UUIDField()
    centre_id = serializers.UUIDField()
    name = serializers.CharField()
    last_measured = serializers.DateField(allow_null=True)
    method = serializers.CharField()
    model_version = serializers.CharField()
    provisional = serializers.BooleanField()
    level = serializers.CharField()
    score = serializers.IntegerField()
    explanation = serializers.JSONField()


class RiskPage(serializers.Serializer):
    count = serializers.IntegerField()
    snapshot = serializers.CharField()
    results = RiskOutput(many=True)


def reply(data, status=200):
    return Response(data, status=status, headers={"Cache-Control": "no-store"})


def centres(request):
    return scoped_centres(request.user, Centre.objects.filter(deleted_at__isnull=True))


class ChildRiskView(APIView):
    permission_classes = [ChildPermission]

    @extend_schema(operation_id="child_risk", responses=RiskOutput)
    def get(self, request, child_id):
        child = get_object_or_404(eligible_children(), pk=child_id, centre__in=centres(request))
        try:
            return reply(risk_for(child))
        except RiskUnavailable:
            return reply({"detail": "Risk preview unavailable."}, 503)


class CentreRiskView(APIView):
    permission_classes = [ChildPermission]

    @extend_schema(operation_id="centre_risk", parameters=[RiskQuery], responses=RiskPage)
    def get(self, request, centre_id):
        centre = get_object_or_404(centres(request), pk=centre_id)
        query = RiskQuery(data=request.query_params)
        query.is_valid(raise_exception=True)
        if not getattr(settings, "RISK_PREVIEW_ENABLED", False):
            return reply({"detail": "Risk preview unavailable."}, 503)
        level = query.validated_data.get("level")
        before = query.validated_data.get("measured_before")
        rows = []
        try:
            for child in eligible_children().filter(centre=centre).iterator(chunk_size=50):
                row = risk_for(child)
                if level and row["level"] != level:
                    continue
                if before and (not row["last_measured"] or row["last_measured"] >= before.isoformat()):
                    continue
                rows.append(row)
        except RiskUnavailable:
            return reply({"detail": "Risk preview unavailable."}, 503)
        rows.sort(key=lambda r: (LEVELS.index(r["level"]), -r["score"], r["child_id"]))
        snapshot = hashlib.sha256(json.dumps(rows, sort_keys=True).encode()).hexdigest()
        paginator = PageNumberPagination()
        paginator.page_size = 50
        page = paginator.paginate_queryset(rows, request)
        return reply({"count": len(rows), "snapshot": snapshot, "results": page})
