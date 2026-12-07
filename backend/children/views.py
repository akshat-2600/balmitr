from drf_spectacular.utils import OpenApiExample, OpenApiParameter, extend_schema
from rest_framework import filters, mixins, status, viewsets
from rest_framework.exceptions import PermissionDenied, ValidationError
from rest_framework.pagination import PageNumberPagination
from rest_framework.permissions import BasePermission, SAFE_METHODS
from rest_framework.decorators import action
from rest_framework.response import Response

from accounts.models import User
from accounts.permissions import scoped_centres
from centres.models import Centre
from .models import Child
from .serializers import (ChildCreateSerializer, ChildOutputSerializer, ChildRegistrationInputSerializer,
                          ChildTombstonePageSerializer, ConsentEventSerializer)
from .services import register_child, soft_delete_child, update_child


class ChildPermission(BasePermission):
    def has_permission(self, request, view):
        user = request.user
        if not user.is_authenticated or not user.is_active:
            return False
        if user.is_superuser:
            return True
        if request.method in SAFE_METHODS:
            return user.role in (User.Role.ADMIN, User.Role.SUPERVISOR, User.Role.AWW)
        return user.role in (User.Role.ADMIN, User.Role.AWW)


class ChildPagination(PageNumberPagination):
    page_size = 25
    page_size_query_param = "page_size"
    max_page_size = 100


class ChildViewSet(mixins.ListModelMixin, mixins.RetrieveModelMixin, viewsets.GenericViewSet):
    serializer_class = ChildOutputSerializer
    permission_classes = [ChildPermission]
    pagination_class = ChildPagination
    filter_backends = [filters.SearchFilter]
    search_fields = ["name"]

    def get_queryset(self):
        centres = scoped_centres(self.request.user, Centre.objects.filter(deleted_at__isnull=True))
        queryset = Child.objects.filter(centre__in=centres, deleted_at__isnull=True).order_by("name", "id")
        centre_id = self.request.query_params.get("centre_id")
        if centre_id:
            from uuid import UUID
            try:
                centre_id = UUID(centre_id)
            except ValueError:
                raise ValidationError({"centre_id": "Enter a valid UUID."})
            queryset = queryset.filter(centre_id=centre_id)
        return queryset

    @extend_schema(request=ChildCreateSerializer, responses={200: ChildOutputSerializer, 201: ChildOutputSerializer},
                   examples=[OpenApiExample("Synthetic registration", request_only=True, value={
                       "client_uuid": "11111111-1111-4111-8111-111111111111",
                       "centre_id": "22222222-2222-4222-8222-222222222222",
                       "name": "Synthetic child", "date_of_birth": "2025-01-01", "sex": "F",
                       "guardian": {"name": "Synthetic guardian"},
                       "consent": {"status": "pending"},
                   })])
    def create(self, request):
        serializer = ChildCreateSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        data = dict(serializer.validated_data)
        centre = scoped_centres(request.user, Centre.objects.filter(
            pk=data.pop("centre_id"), deleted_at__isnull=True)).first()
        if centre is None:
            raise ValidationError({"centre_id": "Centre is unavailable."})
        # A retried offline create is safe only when the entire payload matches
        # a record visible in the requested centre; never reveal other records.
        existing = self.get_queryset().filter(centre=centre, client_uuid=data["client_uuid"]).first()
        if existing is not None:
            link = existing.guardian_links.select_related("guardian").order_by("id").first()
            guardian = data["guardian"]
            consent = data["consent"]
            matches = (link is not None and existing.name == data["name"] and
                       existing.date_of_birth == data["date_of_birth"] and existing.sex == data["sex"] and
                       link.guardian.name == guardian["name"] and link.guardian.contact == guardian.get("contact", "") and
                       link.guardian.locality == guardian.get("locality", "") and
                       link.relationship == guardian.get("relationship", "") and
                       existing.consent_status == consent["status"] and
                       existing.consent_notice_version == consent.get("notice_version", ""))
            if not matches:
                raise ValidationError({"detail": "Operation ID conflicts with an existing registration."})
            return Response(ChildOutputSerializer(existing).data)
        child = register_child(centre=centre, actor=request.user, data=data, request_id=getattr(request, "request_id", None))
        return Response(ChildOutputSerializer(child).data, status=status.HTTP_201_CREATED)

    @extend_schema(request=ChildRegistrationInputSerializer, responses=ChildOutputSerializer)
    def update(self, request, pk=None):
        child = self.get_object()
        serializer = ChildRegistrationInputSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        return Response(ChildOutputSerializer(update_child(child=child, actor=request.user,
                                                         data=serializer.validated_data,
                                                         request_id=getattr(request, "request_id", None))).data)

    @extend_schema(responses={204: None}, description="Soft-delete a child within an administrator's assigned centre.")
    def destroy(self, request, pk=None):
        if not (request.user.is_superuser or request.user.role == User.Role.ADMIN):
            raise PermissionDenied("Only an assigned administrator may delete a child.")
        child = self.get_object()
        soft_delete_child(child=child, actor=request.user, request_id=getattr(request, "request_id", None))
        return Response(status=status.HTTP_204_NO_CONTENT)

    @extend_schema(responses=ConsentEventSerializer(many=True))
    @action(detail=True, methods=["get"], url_path="consent-history")
    def consent_history(self, request, pk=None):
        child = self.get_object()
        return Response(ConsentEventSerializer(child.consent_events.order_by("id"), many=True).data)

    @extend_schema(parameters=[
        OpenApiParameter("centre_id", type=str, required=True, description="Assigned centre UUID."),
        OpenApiParameter("after", type=str, required=False, description="Last client UUID from the previous page."),
    ], responses=ChildTombstonePageSerializer)
    @action(detail=False, methods=["get"], url_path="deleted")
    def deleted(self, request):
        from uuid import UUID

        try:
            centre_id = UUID(request.query_params.get("centre_id", ""))
            after_value = request.query_params.get("after")
            after = UUID(after_value) if after_value else None
        except (ValueError, TypeError, AttributeError):
            raise ValidationError({"detail": "Provide a valid centre ID and cursor."})
        centres = scoped_centres(request.user, Centre.objects.filter(deleted_at__isnull=True))
        if not centres.filter(pk=centre_id).exists():
            raise ValidationError({"centre_id": "Centre is unavailable."})
        queryset = Child.objects.filter(centre_id=centre_id, deleted_at__isnull=False).order_by("client_uuid")
        if after is not None:
            queryset = queryset.filter(client_uuid__gt=after)
        rows = list(queryset.values("client_uuid", "deleted_at")[:201])
        page = rows[:200]
        return Response(ChildTombstonePageSerializer({
            "results": page,
            "next_after": page[-1]["client_uuid"] if len(rows) > 200 else None,
        }).data)
