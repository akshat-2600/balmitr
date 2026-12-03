import uuid

from django.conf import settings
from django.db import models


class State(models.Model):
    code = models.CharField(max_length=16, primary_key=True)
    name = models.CharField(max_length=255)
    local_name = models.CharField(max_length=255, blank=True)
    kind = models.CharField(max_length=1, choices=[("S", "State"), ("U", "Union territory")])
    source_version = models.PositiveIntegerField()

    class Meta:
        ordering = ["name", "code"]

    def __str__(self):
        return self.name


class District(models.Model):
    code = models.CharField(max_length=16, primary_key=True)
    name = models.CharField(max_length=255)
    state = models.ForeignKey(State, on_delete=models.PROTECT, related_name="districts")

    class Meta:
        ordering = ["name", "code"]

    def __str__(self):
        return self.name


class DevelopmentBlock(models.Model):
    code = models.CharField(max_length=16, primary_key=True)
    name = models.CharField(max_length=255)
    local_name = models.CharField(max_length=255, blank=True)
    districts = models.ManyToManyField(District, through="DevelopmentBlockDistrict", related_name="development_blocks")
    source_version = models.PositiveIntegerField()

    class Meta:
        ordering = ["name", "code"]

    def __str__(self):
        return self.name


class DevelopmentBlockDistrict(models.Model):
    block = models.ForeignKey(DevelopmentBlock, on_delete=models.PROTECT, related_name="district_links")
    district = models.ForeignKey(District, on_delete=models.PROTECT, related_name="block_links")

    class Meta:
        constraints = [models.UniqueConstraint(fields=["block", "district"], name="unique_lgd_block_district")]


class Centre(models.Model):
    id = models.UUIDField(primary_key=True, default=uuid.uuid4, editable=False)
    name = models.CharField(max_length=200)
    code = models.CharField(max_length=64, unique=True, null=True, blank=True)
    locality = models.CharField(max_length=200, blank=True)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)
    created_by = models.ForeignKey(settings.AUTH_USER_MODEL, null=True, blank=True, on_delete=models.PROTECT, related_name="centres_created")
    updated_by = models.ForeignKey(settings.AUTH_USER_MODEL, null=True, blank=True, on_delete=models.PROTECT, related_name="centres_updated")
    version = models.PositiveIntegerField(default=1)
    deleted_at = models.DateTimeField(null=True, blank=True)

    def __str__(self):
        return self.name
