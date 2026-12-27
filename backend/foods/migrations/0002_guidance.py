from django.db import migrations, models


class Migration(migrations.Migration):
    dependencies = [("foods", "0001_initial")]
    operations = [
        migrations.CreateModel(name="HouseholdPortion", fields=[
            ("id", models.BigAutoField(auto_created=True, primary_key=True, serialize=False, verbose_name="ID")),
            ("food", models.ForeignKey(on_delete=models.CASCADE, related_name="portions", to="foods.fooditem")),
            ("min_months", models.PositiveSmallIntegerField()),
            ("max_months", models.PositiveSmallIntegerField()),
            ("portion_en", models.CharField(max_length=100)),
            ("portion_hi", models.CharField(max_length=100)),
            ("reviewer", models.CharField(max_length=150)),
            ("source", models.URLField(max_length=500)),
            ("reviewed", models.BooleanField(default=False)),
        ]),
        migrations.AddField("recipe", "steps_hi", models.TextField(blank=True)),
        migrations.AddField("recipe", "draft_key", models.SlugField(unique=True, null=True, blank=True)),
        migrations.AddField("recipe", "reviewer", models.CharField(max_length=150, blank=True)),
        migrations.AddField("recipe", "source", models.URLField(max_length=500, blank=True)),
        migrations.CreateModel(name="Guidance", fields=[
            ("id", models.BigAutoField(auto_created=True, primary_key=True, serialize=False, verbose_name="ID")),
            ("topic", models.SlugField()),
            ("min_months", models.PositiveSmallIntegerField()),
            ("max_months", models.PositiveSmallIntegerField()),
            ("language", models.CharField(max_length=2, choices=[("en", "English"), ("hi", "Hindi")])),
            ("title", models.CharField(max_length=160)),
            ("body", models.TextField()),
            ("source", models.URLField(max_length=500)),
            ("reviewer", models.CharField(max_length=150, blank=True)),
            ("translation_reviewer", models.CharField(max_length=150, blank=True)),
            ("reviewed", models.BooleanField(default=False)),
        ], options={"constraints": [
            models.UniqueConstraint(fields=["topic", "language", "min_months"], name="unique_guidance_band"),
            models.CheckConstraint(condition=models.Q(max_months__gte=models.F("min_months")), name="guidance_band"),
        ]}),
    ]
