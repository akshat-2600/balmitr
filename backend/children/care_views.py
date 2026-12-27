from django.db import IntegrityError, transaction
from django.shortcuts import get_object_or_404
from django.utils import timezone
from drf_spectacular.utils import extend_schema
from rest_framework import mixins, serializers, viewsets
from rest_framework.decorators import action
from rest_framework.response import Response

from accounts.models import AuditEvent, User
from .care_serializers import (
    CareQuery, InterventionSerializer, OutcomeSerializer, ReferralSerializer,
    TaskQuery, TaskSerializer, VisitSerializer,
)
from .care_service import outcome, visible_children
from .sync_metadata import Conflict
from .views import ChildPagination, ChildPermission


class CarePermission(ChildPermission):
    def has_permission(self, request, view):
        if not super().has_permission(request, view):
            return False
        return request.method not in ("POST", "PATCH") or request.user.role == User.Role.AWW


class CareViewSet(mixins.RetrieveModelMixin, viewsets.GenericViewSet):
    permission_classes = [CarePermission]
    pagination_class = ChildPagination
    http_method_names = ["get", "post", "patch", "head", "options"]
    query_class = CareQuery
    ordering = ("-updated_at", "id")

    def audit(self, record, action):
        AuditEvent.objects.create(actor=self.request.user, entity_type=record._meta.model_name,
                                  entity_id=record.pk, action=action,
                                  request_id=getattr(self.request, "request_id", None))

    def finalize_response(self, *args, **kwargs):
        response = super().finalize_response(*args, **kwargs)
        response["Cache-Control"] = "no-store"
        return response

    def get_queryset(self):
        model = self.serializer_class.Meta.model
        if getattr(self, "swagger_fake_view", False):
            return model.objects.none()
        return model.objects.filter(
            child__in=visible_children(self.request.user), deleted_at__isnull=True,
        ).order_by(*self.ordering)

    def filter_records(self, rows, params):
        if "child_id" in params:
            rows = rows.filter(child_id=params["child_id"])
        if "centre_id" in params:
            rows = rows.filter(child__centre_id=params["centre_id"])
        return rows

    @extend_schema(parameters=[CareQuery])
    def list(self, request):
        query = self.query_class(data=request.query_params)
        query.is_valid(raise_exception=True)
        rows = self.filter_records(self.get_queryset(), query.validated_data)
        page = self.paginate_queryset(rows)
        return self.get_paginated_response(self.get_serializer(page, many=True).data)

    @transaction.atomic
    def create(self, request):
        if not isinstance(request.data, dict):
            raise serializers.ValidationError("Expected an object.")
        child_id = serializers.UUIDField().run_validation(request.data.get("child_id"))
        child = get_object_or_404(visible_children(request.user).select_for_update(), pk=child_id)
        serializer = self.get_serializer(data=request.data, context={"child": child})
        serializer.is_valid(raise_exception=True)
        try:
            with transaction.atomic():
                record = serializer.save(created_by=request.user)
        except IntegrityError as exc:
            raise Conflict() from exc
        self.audit(record, "create")
        return Response(serializer.data, status=201)

    @transaction.atomic
    def partial_update(self, request, pk=None):
        original = self.get_object()
        child = get_object_or_404(visible_children(request.user).select_for_update(), pk=original.child_id)
        current = get_object_or_404(self.get_queryset().select_for_update(), pk=original.pk, child=child)
        serializer = self.get_serializer(current, data=request.data, partial=True, context={"child": child})
        serializer.is_valid(raise_exception=True)
        serializer.save(version=current.version + 1)
        self.audit(current, "update")
        return Response(serializer.data)


class TaskViewSet(CareViewSet):
    serializer_class = TaskSerializer
    query_class = TaskQuery
    ordering = ("due_on", "id")

    @extend_schema(parameters=[TaskQuery])
    def list(self, request):
        return super().list(request)

    def filter_records(self, rows, params):
        rows = super().filter_records(rows, params)
        bucket = params.get("bucket")
        if not bucket:
            return rows
        if bucket == "completed":
            return rows.filter(completed_on__isnull=False)
        lookup = {"due": "due_on", "overdue": "due_on__lt", "upcoming": "due_on__gt"}[bucket]
        return rows.filter(completed_on__isnull=True, **{lookup: timezone.localdate()})


class VisitViewSet(CareViewSet):
    serializer_class = VisitSerializer
    ordering = ("-visited_on", "id")


class ReferralViewSet(CareViewSet):
    serializer_class = ReferralSerializer


class InterventionViewSet(CareViewSet):
    serializer_class = InterventionSerializer
    ordering = ("-occurred_on", "id")

    @extend_schema(responses=OutcomeSerializer)
    @action(detail=True, methods=["get"], pagination_class=None)
    def outcome(self, request, pk=None):
        record = self.get_object()
        try:
            return Response(outcome(record))
        except (ImportError, OSError, ValueError):
            return Response({"detail": "Growth comparison unavailable."}, status=503)
