from django.db import migrations, models


class Migration(migrations.Migration):
    dependencies = [("children", "0005_recommendationfeedback")]
    operations = [
        migrations.CreateModel(
            name="RiskAssessment",
            fields=[
                ("child", models.OneToOneField(on_delete=models.CASCADE, primary_key=True,
                                                serialize=False, to="children.child")),
                ("fingerprint", models.CharField(max_length=64)),
                ("level", models.CharField(max_length=12)),
                ("score", models.PositiveIntegerField()),
                ("method", models.CharField(max_length=12)),
                ("model_version", models.CharField(max_length=64)),
                ("explanation", models.JSONField()),
                ("assessed_at", models.DateTimeField(auto_now=True)),
            ],
        ),
    ]
