from django.db import migrations, models


CARE = ("followuptask", "homevisit", "intervention", "referral")


class Migration(migrations.Migration):
    dependencies = [("children", "0007_care_records")]

    operations = [
        migrations.AddField(
            model_name=name, name="deleted_at", field=models.DateTimeField(blank=True, null=True),
        )
        for name in CARE
    ] + [
        migrations.AddIndex(
            model_name=name, index=models.Index(fields=["updated_at", "id"], name=f"{name}_delta_idx"),
        )
        for name in (*CARE, "measurement")
    ]
