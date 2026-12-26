from django.db import migrations, models


class Migration(migrations.Migration):
    dependencies = [("children", "0004_growthassessment")]
    operations = [
        migrations.CreateModel(
            name="RecommendationFeedback",
            fields=[
                ("receipt", models.UUIDField(editable=False, primary_key=True, serialize=False)),
                ("rules_version", models.CharField(max_length=64)),
                ("helpful", models.BooleanField()),
                ("updated_at", models.DateTimeField(auto_now=True)),
            ],
        ),
    ]
