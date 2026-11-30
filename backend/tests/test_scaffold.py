from io import StringIO

from django.apps import apps
from django.core.management import call_command
from django.core.management.base import CommandError
from django.test import SimpleTestCase, override_settings
from django.urls import reverse


class ScaffoldTests(SimpleTestCase):
    def test_apps_are_registered(self):
        for name in ("accounts", "centres", "children"):
            self.assertTrue(apps.is_installed(name))

    def test_schema_and_swagger_routes(self):
        self.assertEqual(self.client.get(reverse("schema")).status_code, 200)
        response = self.client.get(reverse("swagger-ui"))
        self.assertEqual(response.status_code, 200)
        self.assertContains(response, reverse("schema"))

    @override_settings(DEBUG=False)
    def test_seed_is_disabled_outside_debug(self):
        with self.assertRaises(CommandError):
            call_command("seed_dev", stdout=StringIO())

    @override_settings(DEBUG=True)
    def test_seed_is_safe_placeholder(self):
        out = StringIO()
        call_command("seed_dev", stdout=out)
        self.assertIn("No seed records defined", out.getvalue())
