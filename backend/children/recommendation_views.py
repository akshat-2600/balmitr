"""Centre-scoped API boundary; recommendations are unavailable pending dependencies."""
from drf_spectacular.utils import extend_schema
from rest_framework import serializers, status
from rest_framework.response import Response
from rest_framework.views import APIView

from .measurement_views import scoped_child
from .views import ChildPermission


class RecommendationUnavailableSerializer(serializers.Serializer):
    detail = serializers.CharField()


class RecommendationView(APIView):
    permission_classes = [ChildPermission]
    serializer_class = RecommendationUnavailableSerializer

    @extend_schema(responses={503: RecommendationUnavailableSerializer},
                   description="Unavailable until reviewed food data, rules and allergy capture are integrated.")
    def get(self, request, child_id):
        scoped_child(request, child_id)
        response = Response({"detail": "Recommendations are not available."},
                            status=status.HTTP_503_SERVICE_UNAVAILABLE)
        response["Cache-Control"] = "no-store"
        return response
