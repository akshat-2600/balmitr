from drf_spectacular.utils import extend_schema
from rest_framework import serializers, status
from rest_framework.exceptions import PermissionDenied
from rest_framework.response import Response
from rest_framework.views import APIView

from accounts.permissions import scoped_centres
from centres.models import Centre
from .growth_service import GrowthUnavailable, reference_curves
from .views import ChildPermission


class CurvesQuerySerializer(serializers.Serializer):
    indicator = serializers.ChoiceField(choices=["wfa", "lhfa", "wfl", "wfh"])
    sex = serializers.ChoiceField(choices=["M", "F"])
    page = serializers.IntegerField(min_value=1, max_value=10000, default=1)


class CurvePointSerializer(serializers.Serializer):
    x = serializers.FloatField()
    sd = serializers.DictField(child=serializers.FloatField())


class CurvesResponseSerializer(serializers.Serializer):
    source = serializers.CharField()
    indicator = serializers.CharField()
    sex = serializers.CharField()
    reference_version = serializers.CharField()
    engine_version = serializers.CharField()
    table_sha256 = serializers.CharField()
    verification_status = serializers.CharField()
    x_unit = serializers.CharField()
    y_unit = serializers.CharField()
    page = serializers.IntegerField()
    page_size = serializers.IntegerField()
    total = serializers.IntegerField()
    next_page = serializers.IntegerField(allow_null=True)
    points = CurvePointSerializer(many=True)


class ReferenceCurvesView(APIView):
    permission_classes = [ChildPermission]
    serializer_class = CurvesResponseSerializer

    @extend_schema(parameters=[CurvesQuerySerializer], responses={200: CurvesResponseSerializer},
                   description="WHO 2006 reference curves, page size 100; review status is provisional.")
    def get(self, request):
        if not scoped_centres(request.user, Centre.objects.filter(deleted_at__isnull=True)).exists():
            raise PermissionDenied("An active centre assignment is required.")
        serializer = CurvesQuerySerializer(data=request.query_params)
        serializer.is_valid(raise_exception=True)
        try:
            curves = reference_curves(**serializer.validated_data)
        except GrowthUnavailable:
            return Response({"detail": "Growth reference data is unavailable."}, status=status.HTTP_503_SERVICE_UNAVAILABLE)
        return Response(curves)
