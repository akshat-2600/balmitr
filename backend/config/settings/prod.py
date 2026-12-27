import re
from datetime import timedelta as duration

from django.core.exceptions import ImproperlyConfigured as ConfigurationError

from . import base
from .base import *  # noqa: F403

for host in base.ALLOWED_HOSTS:
    if len(host) > 253 or not re.fullmatch(r"(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}", host):
        raise ConfigurationError("Use explicit DNS names in DJANGO_ALLOWED_HOSTS")
if not base.ALLOWED_HOSTS:
    raise ConfigurationError("DJANGO_ALLOWED_HOSTS is required")

_jwt_key = base.required_env("BALMITR_JWT_KEY")
if _jwt_key == base.SECRET_KEY or any(len(k) < 50 or len(set(k)) < 5 for k in (base.SECRET_KEY, _jwt_key)):
    raise ConfigurationError("Provide distinct random Django and JWT keys of at least 50 characters")
SIMPLE_JWT = {**base.SIMPLE_JWT, "SIGNING_KEY": _jwt_key, "ACCESS_TOKEN_LIFETIME": duration(minutes=10)}
REST_FRAMEWORK = {
    **base.REST_FRAMEWORK,
    "DEFAULT_RENDERER_CLASSES": ["rest_framework.renderers.JSONRenderer"],
    "NUM_PROXIES": 1,
    "DEFAULT_THROTTLE_CLASSES": [
        "rest_framework.throttling.AnonRateThrottle",
        "rest_framework.throttling.UserRateThrottle",
    ],
    "DEFAULT_THROTTLE_RATES": {**base.REST_FRAMEWORK["DEFAULT_THROTTLE_RATES"],
                               "anon": "60/minute", "user": "300/minute"},
}
# Only behind the loopback proxy that overwrites both forwarding headers.
SECURE_PROXY_SSL_HEADER = ("HTTP_X_FORWARDED_PROTO", "https")
SECURE_HSTS_SECONDS = 3600
SECURE_HSTS_INCLUDE_SUBDOMAINS = True
SECURE_REFERRER_POLICY = "no-referrer"
SESSION_COOKIE_HTTPONLY = True
CSRF_COOKIE_HTTPONLY = True
# Dedicated staging hostname only. Increase HSTS and consider preload after DNS review.
SECURE_HSTS_PRELOAD = False

SESSION_COOKIE_SECURE = True
CSRF_COOKIE_SECURE = True
SECURE_CONTENT_TYPE_NOSNIFF = True
SECURE_SSL_REDIRECT = True
