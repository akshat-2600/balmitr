import uuid

from django.conf import settings
from django.db import migrations, models


class Migration(migrations.Migration):
    dependencies = [("children", "0010_caregiver_access"), migrations.swappable_dependency(settings.AUTH_USER_MODEL)]
    operations = [
        migrations.AddIndex(model_name=kind, index=models.Index(
            fields=["child", "deleted_at", field], name=name))
        for kind, field, name in [
            ("followuptask", "due_on", "task_analytics_idx"),
            ("intervention", "occurred_on", "event_analytics_idx"),
            ("referral", "created_at", "referral_analytics_idx"),
        ]
    ] + [
        migrations.CreateModel(name="ReportJob", fields=[
            ("id", models.UUIDField(default=uuid.uuid4, editable=False, primary_key=True, serialize=False)),
            ("month", models.CharField(max_length=7)),
            ("state", models.CharField(default="queued", max_length=12)),
            ("expires_at", models.DateTimeField(db_index=True)),
            ("fingerprint", models.CharField(blank=True, max_length=64)),
            ("document", models.BinaryField(null=True)),
            ("child", models.ForeignKey(null=True, on_delete=models.CASCADE, to="children.child")),
            ("centre", models.ForeignKey(on_delete=models.CASCADE, to="centres.centre")),
            ("owner", models.ForeignKey(on_delete=models.CASCADE, to=settings.AUTH_USER_MODEL)),
        ]),
    ]
