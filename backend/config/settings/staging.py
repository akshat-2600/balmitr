"""Dedicated synthetic-data environment. Production keeps preview features disabled."""
from django.core.exceptions import ImproperlyConfigured as StageError

from . import base as stage_base
from .prod import *  # noqa: F403

if stage_base.required_env("BALMITR_DATA_MODE") != "synthetic" or not stage_base.GROWTH_ASSESSMENT_ENABLED:
    raise StageError("Staging requires synthetic data and the growth package")

RISK_PREVIEW_ENABLED = True
