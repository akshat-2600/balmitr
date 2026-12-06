import uuid

import django.db.models.deletion
from django.db import migrations, models


class Migration(migrations.Migration):
    dependencies = [("children", "0001_initial")]

    operations = [
        migrations.CreateModel(
            name="Guardian",
            fields=[
                ("id", models.UUIDField(default=uuid.uuid4, editable=False, primary_key=True, serialize=False)),
                ("name", models.CharField(max_length=200)),
                ("contact", models.CharField(blank=True, max_length=200)),
                ("locality", models.CharField(blank=True, max_length=200)),
            ],
        ),
        migrations.CreateModel(
            name="GuardianChild",
            fields=[
                ("id", models.BigAutoField(auto_created=True, primary_key=True, serialize=False, verbose_name="ID")),
                ("relationship", models.CharField(blank=True, max_length=100)),
                ("access_active", models.BooleanField(default=False)),
                ("child", models.ForeignKey(on_delete=django.db.models.deletion.PROTECT, related_name="guardian_links", to="children.child")),
                ("guardian", models.ForeignKey(on_delete=django.db.models.deletion.PROTECT, related_name="child_links", to="children.guardian")),
            ],
            options={"constraints": [models.UniqueConstraint(fields=("guardian", "child"), name="unique_guardian_child")]},
        ),
        migrations.AddField(
            model_name="guardian", name="children",
            field=models.ManyToManyField(related_name="guardians", through="children.GuardianChild", to="children.child"),
        ),
    ]
