from django.conf import settings
from django.db import migrations, models


class Migration(migrations.Migration):
    dependencies = [("children", "0009_sync_receipt"), migrations.swappable_dependency(settings.AUTH_USER_MODEL)]
    operations = [migrations.CreateModel(
        name="CaregiverAccess",
        fields=[
            ("id", models.BigAutoField(auto_created=True, primary_key=True, serialize=False, verbose_name="ID")),
            ("digest", models.CharField(editable=False, max_length=64, null=True, unique=True)),
            ("expires_at", models.DateTimeField()),
            ("redeemed_at", models.DateTimeField(editable=False, null=True)),
            ("link", models.OneToOneField(on_delete=models.CASCADE, to="children.guardianchild")),
            ("recipient", models.ForeignKey(on_delete=models.CASCADE, to=settings.AUTH_USER_MODEL)),
            ("issued_by", models.ForeignKey(on_delete=models.PROTECT, related_name="issued_caregiver_access",
                                           to=settings.AUTH_USER_MODEL)),
        ],
    )]
