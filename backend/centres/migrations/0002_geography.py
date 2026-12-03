import django.db.models.deletion
from django.db import migrations, models


class Migration(migrations.Migration):
    dependencies = [("centres", "0001_initial")]
    operations = [
        migrations.CreateModel(
            name="State",
            fields=[
                ("code", models.CharField(max_length=16, primary_key=True, serialize=False)),
                ("name", models.CharField(max_length=255)),
                ("local_name", models.CharField(blank=True, max_length=255)),
                ("kind", models.CharField(choices=[("S", "State"), ("U", "Union territory")], max_length=1)),
                ("source_version", models.PositiveIntegerField()),
            ],
            options={"ordering": ["name", "code"]},
        ),
        migrations.CreateModel(
            name="District",
            fields=[
                ("code", models.CharField(max_length=16, primary_key=True, serialize=False)),
                ("name", models.CharField(max_length=255)),
                ("state", models.ForeignKey(on_delete=django.db.models.deletion.PROTECT, related_name="districts", to="centres.state")),
            ],
            options={"ordering": ["name", "code"]},
        ),
        migrations.CreateModel(
            name="DevelopmentBlock",
            fields=[
                ("code", models.CharField(max_length=16, primary_key=True, serialize=False)),
                ("name", models.CharField(max_length=255)),
                ("local_name", models.CharField(blank=True, max_length=255)),
                ("source_version", models.PositiveIntegerField()),
            ],
            options={"ordering": ["name", "code"]},
        ),
        migrations.CreateModel(
            name="DevelopmentBlockDistrict",
            fields=[
                ("id", models.BigAutoField(auto_created=True, primary_key=True, serialize=False, verbose_name="ID")),
                ("block", models.ForeignKey(on_delete=django.db.models.deletion.PROTECT, related_name="district_links", to="centres.developmentblock")),
                ("district", models.ForeignKey(on_delete=django.db.models.deletion.PROTECT, related_name="block_links", to="centres.district")),
            ],
            options={"constraints": [models.UniqueConstraint(fields=("block", "district"), name="unique_lgd_block_district")]},
        ),
        migrations.AddField(
            model_name="developmentblock",
            name="districts",
            field=models.ManyToManyField(related_name="development_blocks", through="centres.DevelopmentBlockDistrict", to="centres.district"),
        ),
    ]
