from django.shortcuts import get_object_or_404
from drf_spectacular.utils import extend_schema
from rest_framework import status
from rest_framework.exceptions import PermissionDenied
from rest_framework.pagination import PageNumberPagination
from rest_framework.response import Response
from rest_framework.views import APIView

from accounts.models import User
from accounts.permissions import scoped_centres
from centres.models import Centre
from .measurement_serializers import MeasurementInputSerializer, MeasurementOutputSerializer, MeasurementPageSerializer, MeasurementUpdateSerializer
from .measurement_services import delete_measurement, edit_measurement, record_measurement
from .models import Child, Measurement
from .models import GrowthAssessment
from .assessment_history import AssessmentHistoryPageSerializer, AssessmentHistorySerializer, TrendSerializer, descriptive_trend
from .views import ChildPermission


def scoped_child(request, child_id):
    centres = scoped_centres(request.user, Centre.objects.filter(deleted_at__isnull=True))
    return get_object_or_404(Child.objects.filter(centre__in=centres, deleted_at__isnull=True), pk=child_id)


class MeasurementPagination(PageNumberPagination):
    page_size = 25
    page_size_query_param = "page_size"
    max_page_size = 100


class MeasurementListView(APIView):
    permission_classes = [ChildPermission]
    serializer_class = MeasurementOutputSerializer

    @extend_schema(operation_id="measurement_list", responses=MeasurementPageSerializer)
    def get(self, request, child_id):
        child = scoped_child(request, child_id)
        rows = Measurement.objects.filter(child=child, deleted_at__isnull=True).select_related("child").order_by("-measurement_date", "-created_at", "id")
        paginator = MeasurementPagination()
        return paginator.get_paginated_response(MeasurementOutputSerializer(paginator.paginate_queryset(rows, request), many=True).data)

    @extend_schema(request=MeasurementInputSerializer, responses={200: MeasurementOutputSerializer, 201: MeasurementOutputSerializer})
    def post(self, request, child_id):
        child = scoped_child(request, child_id)
        serializer = MeasurementInputSerializer(data=request.data, context={"child": child})
        serializer.is_valid(raise_exception=True)
        measurement, created = record_measurement(child=child, actor=request.user, data=serializer.validated_data, request_id=getattr(request, "request_id", None))
        return Response(MeasurementOutputSerializer(measurement).data, status=status.HTTP_201_CREATED if created else status.HTTP_200_OK)


class MeasurementDetailView(APIView):
    permission_classes = [ChildPermission]
    serializer_class = MeasurementOutputSerializer

    def get_item(self, request, child_id, measurement_id):
        child = scoped_child(request, child_id)
        return get_object_or_404(Measurement.objects.select_related("child"), child=child, pk=measurement_id, deleted_at__isnull=True)

    @extend_schema(operation_id="measurement_retrieve", responses=MeasurementOutputSerializer)
    def get(self, request, child_id, measurement_id):
        return Response(MeasurementOutputSerializer(self.get_item(request, child_id, measurement_id)).data)

    @extend_schema(request=MeasurementUpdateSerializer, responses=MeasurementOutputSerializer)
    def put(self, request, child_id, measurement_id):
        measurement = self.get_item(request, child_id, measurement_id)
        serializer = MeasurementUpdateSerializer(data=request.data, context={"child": measurement.child})
        serializer.is_valid(raise_exception=True)
        item = edit_measurement(measurement=measurement, actor=request.user, data=serializer.validated_data, request_id=getattr(request, "request_id", None))
        return Response(MeasurementOutputSerializer(item).data)

    @extend_schema(responses={204: None})
    def delete(self, request, child_id, measurement_id):
        if not (request.user.is_superuser or request.user.role == User.Role.ADMIN):
            raise PermissionDenied("Only an assigned administrator may delete a measurement.")
        item = self.get_item(request, child_id, measurement_id)
        delete_measurement(measurement=item, actor=request.user, request_id=getattr(request, "request_id", None))
        return Response(status=status.HTTP_204_NO_CONTENT)


class GrowthHistoryView(MeasurementListView):
    """History is raw measurements only; assessment is explicitly unavailable."""
    http_method_names = ["get", "head", "options"]

    @extend_schema(operation_id="growth_history_list", responses=MeasurementPageSerializer)
    def get(self, request, child_id):
        return super().get(request, child_id)


class AssessmentHistoryView(APIView):
    permission_classes = [ChildPermission]
    serializer_class = AssessmentHistorySerializer

    @extend_schema(operation_id="assessment_history_list", responses=AssessmentHistoryPageSerializer)
    def get(self, request, child_id):
        child = scoped_child(request, child_id)
        rows = GrowthAssessment.objects.filter(measurement__child=child, measurement__deleted_at__isnull=True).select_related("measurement__child").order_by("-measurement_date", "-measurement_version", "-id")
        paginator = MeasurementPagination()
        return paginator.get_paginated_response(AssessmentHistorySerializer(paginator.paginate_queryset(rows, request), many=True).data)


class GrowthTrendView(APIView):
    permission_classes = [ChildPermission]
    serializer_class = TrendSerializer

    @extend_schema(operation_id="growth_trend_retrieve", responses=TrendSerializer)
    def get(self, request, child_id):
        child = scoped_child(request, child_id)
        return Response(TrendSerializer(descriptive_trend(child)).data)
