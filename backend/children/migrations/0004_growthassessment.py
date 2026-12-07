import django.db.models.deletion
from django.db import migrations, models


class Migration(migrations.Migration):
    dependencies = [("children", "0003_consentevent")]
    operations = [
        migrations.CreateModel(
            name="GrowthAssessment",
            fields=[
                ("id", models.BigAutoField(auto_created=True, primary_key=True, serialize=False, verbose_name="ID")),
                ("measurement_version", models.PositiveIntegerField()),
                ("measurement_date", models.DateField()),
                ("child_date_of_birth", models.DateField()),
                ("child_sex", models.CharField(choices=[("F", "Female"), ("M", "Male")], max_length=1)),
                ("engine_version", models.CharField(max_length=64)),
                ("reference_version", models.CharField(max_length=64)),
                ("result", models.JSONField()),
                ("assessed_at", models.DateTimeField(auto_now_add=True)),
                ("measurement", models.ForeignKey(on_delete=django.db.models.deletion.PROTECT, related_name="assessments", to="children.measurement")),
            ],
            options={"constraints": [models.UniqueConstraint(fields=("measurement", "measurement_version"), name="unique_measurement_assessment_version")]},
        ),
    ]
