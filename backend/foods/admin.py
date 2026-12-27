from django.contrib import admin

from .models import FoodItem, Guidance, HouseholdPortion, Recipe, RecipeIngredient

admin.site.register(Guidance)
admin.site.register(HouseholdPortion)


@admin.register(FoodItem)
class FoodItemAdmin(admin.ModelAdmin):
    list_display = ("food_id", "name_en", "group", "price_band", "reviewed")
    list_filter = ("group", "diet", "price_band", "reviewed")
    search_fields = ("food_id", "name_en", "name_hi")


class RecipeIngredientInline(admin.TabularInline):
    model = RecipeIngredient
    extra = 0


@admin.register(Recipe)
class RecipeAdmin(admin.ModelAdmin):
    list_display = ("name_en", "min_age_months", "max_age_months", "reviewed")
    list_filter = ("reviewed",)
    search_fields = ("name_en", "name_hi")
    inlines = (RecipeIngredientInline,)
