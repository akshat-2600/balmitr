import os

# Tests never connect to a configured production or developer database.
os.environ.setdefault("DJANGO_SECRET_KEY", "test-only-secret-not-for-deployment-at-least-32-bytes")
os.environ.setdefault("MYSQL_DATABASE", "unused")
os.environ.setdefault("MYSQL_USER", "unused")
os.environ.setdefault("MYSQL_PASSWORD", "unused")

from .base import *  # noqa: E402,F403

DATABASES = {"default": {"ENGINE": "django.db.backends.sqlite3", "NAME": ":memory:"}}
ALLOWED_HOSTS = ["testserver"]
# Keep throttling and other cache operations away from any configured shared cache.
CACHES = {"default": {"BACKEND": "django.core.cache.backends.locmem.LocMemCache", "LOCATION": "balmitr-tests"}}
