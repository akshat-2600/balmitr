from io import StringIO

from django.core.management import call_command
from django.core.management.base import CommandError
from django.test import TestCase

from children.management.commands.privacy_maintenance import coverage_export


class SecurityTests(TestCase):
    def test_small_cells_and_complements(self):
        for count in (0, 9, 11, 20):
            self.assertEqual(coverage_export(20, count), {"suppressed": True})
        self.assertEqual(coverage_export(20, 10)["ever_measured"], 10)

    def test_empty_export(self):
        output = StringIO()
        call_command("privacy_maintenance", "--export", stdout=output)
        self.assertEqual(output.getvalue().strip(), '{"suppressed": true}')

    def test_retention_requires_explicit_window(self):
        for days in (0, 29, 3651):
            with self.assertRaises(CommandError):
                call_command("privacy_maintenance", "--apply", "--device-days", str(days))

    def test_auth_error_is_not_cacheable(self):
        response = self.client.get("/api/v1/users/me/")
        self.assertEqual(response.status_code, 401)
        self.assertEqual(response["Cache-Control"], "private, no-store")
