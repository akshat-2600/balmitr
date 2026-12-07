"""Ephemeral MySQL service for CI; never point this at a real database."""
from .base import *  # noqa: F403

ALLOWED_HOSTS = ["testserver"]
CACHES = {"default": {"BACKEND": "django.core.cache.backends.locmem.LocMemCache", "LOCATION": "balmitr-ci"}}
