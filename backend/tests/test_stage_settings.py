"""Isolate settings imports from the test runner and any operator credentials."""
import os
from pathlib import Path
import subprocess
import sys
from unittest import TestCase


class StagingSettingsTests(TestCase):
    def load(self, **changes):
        env = dict(DJANGO_ALLOWED_HOSTS="stage.example.org", DJANGO_SECRET_KEY="abcdef012345" * 6,
                   BALMITR_JWT_KEY="fedcba987654" * 6, MYSQL_DATABASE="unused", MYSQL_USER="unused",
                   MYSQL_PASSWORD="unused", BALMITR_DATA_MODE="synthetic", GROWTH_ASSESSMENT_ENABLED="true")
        env.update(changes)
        return subprocess.run(
            [sys.executable, "-c", "from config.settings import staging as s; "
             "assert not s.DEBUG and s.SECURE_SSL_REDIRECT and s.RISK_PREVIEW_ENABLED; "
             "assert s.SIMPLE_JWT['SIGNING_KEY'] != s.SECRET_KEY"],
            env={**os.environ, **env}, cwd=Path(__file__).resolve().parents[1], capture_output=True,
        )

    def test_stage(self):
        self.assertEqual(self.load().returncode, 0)

    def test_unsafe_config_rejected(self):
        for option in (dict(DJANGO_ALLOWED_HOSTS="*"), dict(BALMITR_JWT_KEY="abcdef012345" * 6),
                       dict(BALMITR_DATA_MODE="real"), dict(DJANGO_SECRET_KEY="short")):
            with self.subTest(setting=next(iter(option))):
                self.assertNotEqual(self.load(**option).returncode, 0)
