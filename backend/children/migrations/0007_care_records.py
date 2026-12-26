import uuid

from django.conf import settings
from django.db import migrations, models


def fields():
    return [
        ("id", models.UUIDField(default=uuid.uuid4, editable=False, primary_key=True, serialize=False)),
        ("child", models.ForeignKey(on_delete=models.PROTECT, to="children.child")),
        ("created_by", models.ForeignKey(null=True, on_delete=models.PROTECT, to=settings.AUTH_USER_MODEL)),
        ("version", models.PositiveIntegerField(default=1)),
        ("created_at", models.DateTimeField(auto_now_add=True)),
        ("updated_at", models.DateTimeField(auto_now=True)),
    ]


class Migration(migrations.Migration):
    dependencies = [
        ("children", "0006_riskassessment"),
        migrations.swappable_dependency(settings.AUTH_USER_MODEL),
    ]
    operations = [
        migrations.CreateModel(name="FollowUpTask", fields=fields() + [
            ("due_on", models.DateField(db_index=True)),
            ("completed_on", models.DateField(blank=True, null=True)),
            ("reason", models.CharField(max_length=300)),
            ("source_key", models.CharField(editable=False, max_length=64, null=True, unique=True)),
            ("rules_version", models.CharField(blank=True, max_length=64)),
            ("provisional", models.BooleanField(default=False)),
        ]),
        migrations.CreateModel(name="HomeVisit", fields=fields() + [
            ("visited_on", models.DateField()),
            ("observations", models.CharField(max_length=1000)),
            ("counselling", models.CharField(max_length=1000)),
            ("notes", models.CharField(blank=True, max_length=1000)),
        ]),
        migrations.CreateModel(name="Intervention", fields=fields() + [
            ("occurred_on", models.DateField()),
            ("description", models.CharField(max_length=1000)),
        ]),
        migrations.CreateModel(name="Referral", fields=fields() + [
            ("reason", models.CharField(max_length=300)),
            ("destination", models.CharField(max_length=200)),
            ("status", models.CharField(max_length=10, default="created", choices=[
                ("created", "Created"), ("referred", "Referred"),
                ("attended", "Attended"), ("closed", "Closed"),
            ])),
        ]),
    ]
