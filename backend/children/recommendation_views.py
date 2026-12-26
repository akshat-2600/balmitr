"""Scoped, explicit-input meal suggestions and short-lived feedback receipts."""
from drf_spectacular.utils import extend_schema
from rest_framework import serializers, status
from rest_framework.parsers import JSONParser
from rest_framework.response import Response
from rest_framework.views import APIView

from .measurement_views import scoped_child
from .meal_service import load_context
from .recommendation_service import RecommendationUnavailable
from .views import ChildPermission


class RecommendationUnavailableSerializer(serializers.Serializer):
    detail = serializers.CharField()


class MealOptionsSerializer(serializers.Serializer):
    context = serializers.CharField()
    allergens = serializers.ListField(child=serializers.CharField())
    source = serializers.CharField()
    rules_version = serializers.CharField()
    measurement_date = serializers.DateField()


class MealResultSerializer(MealOptionsSerializer):
    receipt = serializers.UUIDField()
    picks = serializers.ListField(child=serializers.DictField())
    recipes = serializers.ListField(child=serializers.DictField())
    missing_slots = serializers.ListField(child=serializers.CharField())


class StrictInput(serializers.Serializer):
    def to_internal_value(self, data):
        if not isinstance(data, dict) or set(data) != set(self.fields):
            raise serializers.ValidationError({"non_field_errors": ["Unexpected or missing fields."]})
        return super().to_internal_value(data)


class MealRequestSerializer(StrictInput):
    context = serializers.RegexField(r"^[0-9a-f]{64}$")
    diet = serializers.ChoiceField(choices=("veg", "egg", "nonveg"))
    exclude_allergens = serializers.ListField(child=serializers.CharField(max_length=80), max_length=100)
    confirmed = serializers.BooleanField()

    def validate(self, attrs):
        values = self.initial_data["exclude_allergens"]
        if (self.initial_data["confirmed"] is not True or not all(isinstance(x, str) for x in values)
                or len(set(values)) != len(values)):
            raise serializers.ValidationError("Confirm the dietary and allergy information.")
        return attrs


class MealRatingSerializer(StrictInput):
    receipt = serializers.UUIDField()
    helpful = serializers.BooleanField()

    def validate_helpful(self, value):
        if type(self.initial_data["helpful"]) is not bool:
            raise serializers.ValidationError("Use a boolean rating.")
        return value


class MealView(APIView):
    parser_classes = [JSONParser]
    permission_classes = [ChildPermission]
    serializer_class = RecommendationUnavailableSerializer

    def handle_exception(self, exc):
        if isinstance(exc, RecommendationUnavailable):
            return Response({"detail": "Recommendations are not available."},
                            status=status.HTTP_503_SERVICE_UNAVAILABLE)
        return super().handle_exception(exc)

    def finalize_response(self, *args, **kwargs):
        response = super().finalize_response(*args, **kwargs)
        response["Cache-Control"] = "no-store"
        return response


class RecommendationView(MealView):

    @extend_schema(responses={200: MealOptionsSerializer, 503: RecommendationUnavailableSerializer})
    def get(self, request, child_id):
        return Response(load_context(scoped_child(request, child_id), request.user).options)

    @extend_schema(operation_id="meal_suggestions", request=MealRequestSerializer,
                   responses={200: MealResultSerializer, 503: RecommendationUnavailableSerializer})
    def post(self, request, child_id):
        child = scoped_child(request, child_id)
        serializer = MealRequestSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        data = serializer.validated_data
        context = load_context(child, request.user)
        if data["context"] != context.version:
            return Response({"detail": "Reload preferences."}, status=409)
        if set(data["exclude_allergens"]) - set(context.options["allergens"]):
            return Response({"detail": "Unknown allergen."}, status=400)
        return Response(context.generate(data["diet"], data["exclude_allergens"]))


class RecommendationFeedbackView(MealView):
    @extend_schema(operation_id="meal_feedback", request=MealRatingSerializer, responses={204: None})
    def post(self, request, child_id):
        child = scoped_child(request, child_id)
        serializer = MealRatingSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        if not load_context(child, request.user).rate(**serializer.validated_data):
            return Response({"detail": "Result expired or unavailable."}, status=409)
        return Response(status=204)
