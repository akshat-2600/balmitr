import django.db.models.deletion
from django.db import migrations, models


class Migration(migrations.Migration):
    dependencies = [("accounts", "0001_initial"), ("centres", "0001_initial")]
    operations = [
        migrations.CreateModel(
            name="CentreAssignment",
            fields=[
                ("id", models.BigAutoField(auto_created=True, primary_key=True, serialize=False, verbose_name="ID")),
                ("created_at", models.DateTimeField(auto_now_add=True)),
                ("centre", models.ForeignKey(on_delete=django.db.models.deletion.PROTECT, related_name="assignments", to="centres.centre")),
                ("user", models.ForeignKey(on_delete=django.db.models.deletion.PROTECT, related_name="centre_assignments", to="accounts.user")),
            ],
            options={"constraints": [models.UniqueConstraint(fields=("user", "centre"), name="unique_user_centre_assignment")]},
        ),
    ]
