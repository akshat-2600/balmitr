from django.core.exceptions import ValidationError
from django.core.validators import MinValueValidator
from django.db import models


GROUPS = ("cereal_millet", "pulse_legume", "milk_dairy", "egg", "vegetable_green_leafy",
          "vegetable_other", "fruit", "nuts_oilseed", "fat_oil")
NUTRIENTS = ("energy_kcal_100g", "protein_g_100g", "iron_mg_100g", "calcium_mg_100g", "vitamin_a_ug_100g")


class FoodItem(models.Model):
    food_id = models.SlugField(max_length=100, unique=True)
    name_en = models.CharField(max_length=200)
    name_hi = models.CharField(max_length=200, blank=True)
    group = models.CharField(max_length=40, choices=[(x, x) for x in GROUPS])
    diet = models.CharField(max_length=10, choices=[(x, x) for x in ("veg", "egg", "nonveg")])
    min_age_months = models.PositiveSmallIntegerField()
    seasons = models.JSONField(default=list, blank=True)
    regions = models.JSONField(default=list, blank=True)
    price_band = models.CharField(max_length=10, choices=[(x, x) for x in ("low", "medium", "high")])
    tags = models.JSONField(default=list, blank=True)
    allergens = models.JSONField(default=list, blank=True)
    form_note = models.TextField(blank=True)
    energy_kcal_100g = models.DecimalField(max_digits=10, decimal_places=3, null=True, blank=True, validators=[MinValueValidator(0)])
    protein_g_100g = models.DecimalField(max_digits=10, decimal_places=3, null=True, blank=True, validators=[MinValueValidator(0)])
    iron_mg_100g = models.DecimalField(max_digits=10, decimal_places=3, null=True, blank=True, validators=[MinValueValidator(0)])
    calcium_mg_100g = models.DecimalField(max_digits=10, decimal_places=3, null=True, blank=True, validators=[MinValueValidator(0)])
    vitamin_a_ug_100g = models.DecimalField(max_digits=10, decimal_places=3, null=True, blank=True, validators=[MinValueValidator(0)])
    nutrient_source = models.CharField(max_length=500, blank=True)
    reviewed = models.BooleanField(default=False)
    updated_at = models.DateTimeField(auto_now=True)

    def clean(self):
        super().clean()
        errors = {}
        for name in ("seasons", "regions", "tags", "allergens"):
            value = getattr(self, name)
            if not isinstance(value, list) or any(not isinstance(x, str) or not x.strip() for x in value):
                errors[name] = "Use a list of non-empty strings."
        if "seasons" not in errors and (not self.seasons or
                (self.seasons != ["all"] and not set(self.seasons) <= {"summer", "monsoon", "winter"})):
            errors["seasons"] = "Use all or one or more supported seasons."
        if any(getattr(self, field) is not None for field in NUTRIENTS) and not self.nutrient_source.strip():
            errors["nutrient_source"] = "A source is required for nutrient values."
        if errors:
            raise ValidationError(errors)

    def __str__(self):
        return self.name_en


class HouseholdPortion(models.Model):
    food = models.ForeignKey(FoodItem, on_delete=models.CASCADE, related_name="portions")
    min_months = models.PositiveSmallIntegerField()
    max_months = models.PositiveSmallIntegerField()
    portion_en = models.CharField(max_length=100)
    portion_hi = models.CharField(max_length=100)
    reviewer = models.CharField(max_length=150)
    source = models.URLField(max_length=500)
    reviewed = models.BooleanField(default=False)


class Recipe(models.Model):
    name_en = models.CharField(max_length=200)
    name_hi = models.CharField(max_length=200, blank=True)
    steps = models.TextField()
    steps_hi = models.TextField(blank=True)
    draft_key = models.SlugField(unique=True, null=True, blank=True)
    reviewer = models.CharField(max_length=150, blank=True)
    source = models.URLField(max_length=500, blank=True)
    min_age_months = models.PositiveSmallIntegerField()
    max_age_months = models.PositiveSmallIntegerField(null=True, blank=True)
    ingredients = models.ManyToManyField(FoodItem, through="RecipeIngredient", related_name="recipes")
    reviewed = models.BooleanField(default=False)

    def clean(self):
        super().clean()
        if self.max_age_months is not None and self.min_age_months is not None and self.max_age_months < self.min_age_months:
            raise ValidationError({"max_age_months": "Maximum age must not be below minimum age."})

    def __str__(self):
        return self.name_en


class Guidance(models.Model):
    topic = models.SlugField()
    min_months = models.PositiveSmallIntegerField()
    max_months = models.PositiveSmallIntegerField()
    language = models.CharField(max_length=2, choices=[("en", "English"), ("hi", "Hindi")])
    title = models.CharField(max_length=160)
    body = models.TextField()
    source = models.URLField(max_length=500)
    reviewer = models.CharField(max_length=150, blank=True)
    translation_reviewer = models.CharField(max_length=150, blank=True)
    reviewed = models.BooleanField(default=False)

    class Meta:
        constraints = [
            models.UniqueConstraint(fields=["topic", "language", "min_months"], name="unique_guidance_band"),
            models.CheckConstraint(condition=models.Q(max_months__gte=models.F("min_months")), name="guidance_band"),
        ]

    def clean(self):
        if self.reviewed and (not self.reviewer.strip() or
                              (self.language == "hi" and not self.translation_reviewer.strip())):
            raise ValidationError("Reviewed guidance requires named content and applicable language reviewers.")


class RecipeIngredient(models.Model):
    recipe = models.ForeignKey(Recipe, on_delete=models.CASCADE, related_name="ingredient_rows")
    food = models.ForeignKey(FoodItem, on_delete=models.PROTECT)
    quantity = models.DecimalField(max_digits=10, decimal_places=3, null=True, blank=True, validators=[MinValueValidator(0.001)])
    unit = models.CharField(max_length=40, blank=True)

    class Meta:
        constraints = [models.UniqueConstraint(fields=["recipe", "food"], name="unique_recipe_food")]

    def clean(self):
        super().clean()
        if (self.quantity is None) != (not self.unit.strip()):
            raise ValidationError("Quantity and unit must be supplied together.")
