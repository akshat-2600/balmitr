from .base import *  # noqa: F403

DEBUG = True
RISK_PREVIEW_ENABLED = GROWTH_ASSESSMENT_ENABLED  # noqa: F405
# Android Emulator reaches the host through 10.0.2.2. This is development-only.
ALLOWED_HOSTS = ["localhost", "127.0.0.1", "10.0.2.2", "testserver"]
