import subprocess
import sys
from importlib.util import find_spec
from pathlib import Path
from unittest import TestCase, skipUnless
from unittest.mock import patch

from tests.meal_demo import require_classroom_database


class ClassroomStartupTests(TestCase):
    def test_refuses_persistent_databases_and_non_test_settings(self):
        with patch("django.conf.settings") as settings, patch("django.db.connection") as db:
            for module, vendor, name in (
                ("config.settings.dev", "sqlite", ":memory:"),
                ("config.settings.test", "sqlite", "persistent.db"),
                ("config.settings.test", "mysql", ":memory:"),
            ):
                with self.subTest(module=module, vendor=vendor), self.assertRaises(RuntimeError):
                    settings.SETTINGS_MODULE = module
                    db.vendor = vendor
                    db.settings_dict = {"NAME": name}
                    require_classroom_database()

    @skipUnless(find_spec("balmitr_ml"), "Requires the growth image")
    def test_isolated_startup_and_smoke_check(self):
        result = subprocess.run(
            [sys.executable, "-m", "tests.meal_demo", "--check"],
            cwd=Path(__file__).resolve().parents[1], capture_output=True, text=True, timeout=90,
        )
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("Classroom checks passed", result.stdout)
