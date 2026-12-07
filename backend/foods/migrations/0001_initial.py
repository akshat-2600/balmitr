import django.core.validators
import django.db.models.deletion
from django.db import migrations, models


class Migration(migrations.Migration):
    initial = True
    dependencies = []
    operations = [
        migrations.CreateModel(name="FoodItem", fields=[
            ("id", models.BigAutoField(auto_created=True, primary_key=True, serialize=False, verbose_name="ID")),
            ("food_id", models.SlugField(max_length=100, unique=True)),
            ("name_en", models.CharField(max_length=200)),
            ("name_hi", models.CharField(blank=True, max_length=200)),
            ("group", models.CharField(choices=[(x, x) for x in ("cereal_millet", "pulse_legume", "milk_dairy", "egg", "vegetable_green_leafy", "vegetable_other", "fruit", "nuts_oilseed", "fat_oil")], max_length=40)),
            ("diet", models.CharField(choices=[(x, x) for x in ("veg", "egg", "nonveg")], max_length=10)),
            ("min_age_months", models.PositiveSmallIntegerField()),
            ("seasons", models.JSONField(blank=True, default=list)),
            ("regions", models.JSONField(blank=True, default=list)),
            ("price_band", models.CharField(choices=[(x, x) for x in ("low", "medium", "high")], max_length=10)),
            ("tags", models.JSONField(blank=True, default=list)),
            ("allergens", models.JSONField(blank=True, default=list)),
            ("form_note", models.TextField(blank=True)),
            *[(name, models.DecimalField(blank=True, decimal_places=3, max_digits=10, null=True, validators=[django.core.validators.MinValueValidator(0)])) for name in ("energy_kcal_100g", "protein_g_100g", "iron_mg_100g", "calcium_mg_100g", "vitamin_a_ug_100g")],
            ("nutrient_source", models.CharField(blank=True, max_length=500)),
            ("reviewed", models.BooleanField(default=False)),
            ("updated_at", models.DateTimeField(auto_now=True)),
        ]),
        migrations.CreateModel(name="Recipe", fields=[
            ("id", models.BigAutoField(auto_created=True, primary_key=True, serialize=False, verbose_name="ID")),
            ("name_en", models.CharField(max_length=200)),
            ("name_hi", models.CharField(blank=True, max_length=200)),
            ("steps", models.TextField()),
            ("min_age_months", models.PositiveSmallIntegerField()),
            ("max_age_months", models.PositiveSmallIntegerField(blank=True, null=True)),
            ("reviewed", models.BooleanField(default=False)),
        ]),
        migrations.CreateModel(name="RecipeIngredient", fields=[
            ("id", models.BigAutoField(auto_created=True, primary_key=True, serialize=False, verbose_name="ID")),
            ("quantity", models.DecimalField(blank=True, decimal_places=3, max_digits=10, null=True, validators=[django.core.validators.MinValueValidator(0.001)])),
            ("unit", models.CharField(blank=True, max_length=40)),
            ("food", models.ForeignKey(on_delete=django.db.models.deletion.PROTECT, to="foods.fooditem")),
            ("recipe", models.ForeignKey(on_delete=django.db.models.deletion.CASCADE, related_name="ingredient_rows", to="foods.recipe")),
        ], options={"constraints": [models.UniqueConstraint(fields=("recipe", "food"), name="unique_recipe_food")]}),
        migrations.AddField(model_name="recipe", name="ingredients", field=models.ManyToManyField(related_name="recipes", through="foods.RecipeIngredient", to="foods.fooditem")),
    ]
