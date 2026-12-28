import json
from pathlib import Path
from tempfile import TemporaryDirectory

from django.core.management import call_command
from django.core.management.base import CommandError
from django.test import TestCase

from children.management.commands.export_submission import model_docs, verify_routes


class SubmissionTests(TestCase):
    def test_metadata_has_no_record_queries(self):
        with self.assertNumQueries(0):
            docs = model_docs()
        self.assertIn("Child ||--o{ Measurement : child", docs["erd.mmd"])
        self.assertIn("unique_actor_sync_op", docs["dictionary.md"])
        self.assertIn("accounts_user", docs["dictionary.md"])

    def test_missing_routes_are_rejected(self):
        with self.assertRaises(CommandError):
            verify_routes({"paths": {}})

    def test_export_and_protect_existing_files(self):
        with TemporaryDirectory() as folder:
            output = Path(folder)
            call_command("export_submission", "--output", folder)
            schema = json.loads((output / "openapi.json").read_text(encoding="utf8"))
            self.assertEqual(schema["info"]["version"], "1.0.0")
            self.assertEqual(verify_routes(schema), 67)
            with self.assertRaises(CommandError):
                call_command("export_submission", "--output", folder)
