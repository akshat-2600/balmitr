from django.conf import settings
from django.db import migrations, models


class Migration(migrations.Migration):
    dependencies = [("accounts", "0004_auditevent")]
    operations = [
        migrations.CreateModel(name="DeviceToken", fields=[
            ("installation_id", models.UUIDField(primary_key=True, serialize=False)),
            ("token", models.CharField(editable=False, max_length=4096)),
            ("token_digest", models.CharField(editable=False, max_length=64, unique=True)),
            ("refreshed_at", models.DateTimeField(auto_now=True)),
            ("last_reminder_on", models.DateField(editable=False, null=True)),
            ("user", models.ForeignKey(on_delete=models.CASCADE, related_name="push_devices",
                                       to=settings.AUTH_USER_MODEL)),
        ]),
    ]
