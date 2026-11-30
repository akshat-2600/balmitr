import uuid
from decimal import Decimal

import django.core.validators
import django.db.models.deletion
from django.conf import settings
from django.db import migrations, models


class Migration(migrations.Migration):
    initial = True
    dependencies = [
        ("centres", "0001_initial"),
        migrations.swappable_dependency(settings.AUTH_USER_MODEL),
    ]
    operations = [
        migrations.CreateModel(
            name="Child",
            fields=[
                ("id", models.UUIDField(default=uuid.uuid4, editable=False, primary_key=True, serialize=False)),
                ("client_uuid", models.UUIDField(default=uuid.uuid4, editable=False, unique=True)),
                ("name", models.CharField(max_length=200)),
                ("date_of_birth", models.DateField()),
                ("sex", models.CharField(choices=[("F", "Female"), ("M", "Male")], max_length=1)),
                ("consent_status", models.CharField(default="pending", max_length=32)),
                ("consent_notice_version", models.CharField(blank=True, max_length=64)),
                ("consent_recorded_at", models.DateTimeField(blank=True, null=True)),
                ("created_at", models.DateTimeField(auto_now_add=True)),
                ("updated_at", models.DateTimeField(auto_now=True)),
                ("version", models.PositiveIntegerField(default=1)),
                ("deleted_at", models.DateTimeField(blank=True, null=True)),
                ("centre", models.ForeignKey(on_delete=django.db.models.deletion.PROTECT, related_name="children", to="centres.centre")),
                ("created_by", models.ForeignKey(blank=True, null=True, on_delete=django.db.models.deletion.PROTECT, related_name="children_created", to=settings.AUTH_USER_MODEL)),
                ("updated_by", models.ForeignKey(blank=True, null=True, on_delete=django.db.models.deletion.PROTECT, related_name="children_updated", to=settings.AUTH_USER_MODEL)),
            ],
            options={"indexes": [models.Index(fields=["centre", "deleted_at", "name", "id"], name="child_centre_list_idx"), models.Index(fields=["centre", "updated_at", "id"], name="child_centre_sync_idx")]},
        ),
        migrations.CreateModel(
            name="Measurement",
            fields=[
                ("id", models.UUIDField(default=uuid.uuid4, editable=False, primary_key=True, serialize=False)),
                ("client_uuid", models.UUIDField(default=uuid.uuid4, editable=False, unique=True)),
                ("measurement_date", models.DateField()),
                ("weight_kg", models.DecimalField(decimal_places=2, max_digits=6, validators=[django.core.validators.MinValueValidator(Decimal("0.01"))])),
                ("length_height_cm", models.DecimalField(decimal_places=2, max_digits=6, validators=[django.core.validators.MinValueValidator(Decimal("0.01"))])),
                ("position", models.CharField(choices=[("lying", "Lying"), ("standing", "Standing")], max_length=8)),
                ("oedema", models.BooleanField()),
                ("muac_mm", models.DecimalField(blank=True, decimal_places=2, max_digits=6, null=True, validators=[django.core.validators.MinValueValidator(Decimal("0.01"))])),
                ("created_at", models.DateTimeField(auto_now_add=True)),
                ("updated_at", models.DateTimeField(auto_now=True)),
                ("version", models.PositiveIntegerField(default=1)),
                ("deleted_at", models.DateTimeField(blank=True, null=True)),
                ("child", models.ForeignKey(on_delete=django.db.models.deletion.PROTECT, related_name="measurements", to="children.child")),
                ("measured_by", models.ForeignKey(on_delete=django.db.models.deletion.PROTECT, related_name="measurements_recorded", to=settings.AUTH_USER_MODEL)),
                ("created_by", models.ForeignKey(blank=True, null=True, on_delete=django.db.models.deletion.PROTECT, related_name="measurements_created", to=settings.AUTH_USER_MODEL)),
                ("updated_by", models.ForeignKey(blank=True, null=True, on_delete=django.db.models.deletion.PROTECT, related_name="measurements_updated", to=settings.AUTH_USER_MODEL)),
            ],
            options={
                "indexes": [models.Index(fields=["child", "measurement_date", "id"], name="measurement_history_idx")],
                "constraints": [
                    models.CheckConstraint(condition=models.Q(weight_kg__gt=0), name="measurement_weight_positive"),
                    models.CheckConstraint(condition=models.Q(length_height_cm__gt=0), name="measurement_height_positive"),
                    models.CheckConstraint(condition=models.Q(muac_mm__isnull=True) | models.Q(muac_mm__gt=0), name="measurement_muac_positive"),
                ],
            },
        ),
    ]
