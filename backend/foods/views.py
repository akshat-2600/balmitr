"""Reviewed catalogue snapshot for authenticated, centre-scoped workers."""
import hashlib
import json

from django.core.exceptions import ValidationError
from drf_spectacular.utils import extend_schema
from rest_framework import serializers, status
from rest_framework.exceptions import PermissionDenied
from rest_framework.response import Response
from rest_framework.views import APIView

from accounts.permissions import scoped_centres
from centres.models import Centre
from children.views import ChildPermission
from .models import FoodItem, NUTRIENTS


UNITS = {"energy_kcal_100g": "kcal", "protein_g_100g": "g", "iron_mg_100g": "mg",
         "calcium_mg_100g": "mg", "vitamin_a_ug_100g": "ug"}
MAX_FOODS = 1000


class NutrientSerializer(serializers.Serializer):
    nutrient = serializers.CharField()
    amount_per_100g = serializers.CharField()
    unit = serializers.CharField()
    source = serializers.CharField()


class CatalogueFoodSerializer(serializers.Serializer):
    food_id = serializers.CharField()
    name_en = serializers.CharField()
    name_hi = serializers.CharField(allow_blank=True)
    group = serializers.CharField()
    diet = serializers.CharField()
    min_age_months = serializers.IntegerField()
    seasons = serializers.ListField(child=serializers.CharField())
    regions = serializers.ListField(child=serializers.CharField())
    price_band = serializers.CharField()
    tags = serializers.ListField(child=serializers.CharField())
    allergens = serializers.ListField(child=serializers.CharField())
    form_note = serializers.CharField(allow_blank=True)
    reviewed = serializers.BooleanField()
    nutrients = NutrientSerializer(many=True)


class CatalogueSerializer(serializers.Serializer):
    version = serializers.CharField()
    results = CatalogueFoodSerializer(many=True)


class FoodCatalogueView(APIView):
    permission_classes = [ChildPermission]
    serializer_class = CatalogueSerializer

    @extend_schema(responses={200: CatalogueSerializer}, description="Bounded, versioned snapshot of reviewed foods; empty until records are reviewed.")
    def get(self, request):
        if not scoped_centres(request.user, Centre.objects.filter(deleted_at__isnull=True)).exists():
            raise PermissionDenied("An active centre assignment is required.")
        rows = list(FoodItem.objects.filter(reviewed=True).order_by("food_id")[:MAX_FOODS + 1])
        if len(rows) > MAX_FOODS:
            return Response({"detail": "Food catalogue is too large."}, status=status.HTTP_503_SERVICE_UNAVAILABLE)
        results = []
        for food in rows:
            try:
                food.full_clean(validate_unique=False, validate_constraints=False)
            except ValidationError:
                return Response({"detail": "Food catalogue is unavailable."}, status=status.HTTP_503_SERVICE_UNAVAILABLE)
            nutrients = [{"nutrient": key, "amount_per_100g": str(getattr(food, key)), "unit": UNITS[key],
                          "source": food.nutrient_source} for key in NUTRIENTS if getattr(food, key) is not None]
            if nutrients and not food.nutrient_source.strip():
                return Response({"detail": "Food catalogue is unavailable."}, status=status.HTTP_503_SERVICE_UNAVAILABLE)
            results.append({"food_id": food.food_id, "name_en": food.name_en, "name_hi": food.name_hi,
                            "group": food.group, "diet": food.diet, "min_age_months": food.min_age_months,
                            "seasons": food.seasons, "regions": food.regions, "price_band": food.price_band,
                            "tags": food.tags, "allergens": food.allergens, "form_note": food.form_note,
                            "reviewed": food.reviewed, "nutrients": nutrients})
        version = hashlib.sha256(json.dumps(results, ensure_ascii=True, sort_keys=True, separators=(",", ":")).encode()).hexdigest()
        response = Response({"version": version, "results": results})
        response["Cache-Control"] = "no-store"
        return response
