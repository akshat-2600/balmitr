"""Real loopback HTTP with isolated Django test data and a single JWT."""
from datetime import timedelta
from http.client import HTTPConnection
from importlib.util import find_spec
from unittest import skipUnless
from urllib.parse import urlsplit

from django.contrib.auth import get_user_model
from django.test import LiveServerTestCase, override_settings
from django.urls import reverse
from django.utils import timezone
from rest_framework_simplejwt.tokens import AccessToken

from accounts.models import CentreAssignment
from centres.models import Centre
from children.models import Child


@skipUnless(find_spec("balmitr_ml"), "requires growth image")
@override_settings(RISK_PREVIEW_ENABLED=True, ALLOWED_HOSTS=["localhost", "127.0.0.1"])
class LiveRiskRevocationTests(LiveServerTestCase):
    def test_same_token_loses_access_immediately(self):
        user = get_user_model().objects.create_user(username="synthetic-live", role="aww")
        centre = Centre.objects.create(name="Synthetic")
        link = CentreAssignment.objects.create(user=user, centre=centre)
        child = Child.objects.create(centre=centre, name="Synthetic", sex="F",
                                     date_of_birth=timezone.localdate() - timedelta(days=400),
                                     consent_status="recorded", consent_recorded_at=timezone.now())
        paths = [reverse("centre-risk", args=[centre.pk]), reverse("child-risk", args=[child.pk])]
        headers = {"Authorization": f"Bearer {AccessToken.for_user(user)}", "Connection": "close"}
        server = urlsplit(self.live_server_url)

        def verify(expected):
            for path in paths:
                conn = HTTPConnection(server.hostname, server.port, timeout=10)
                try:
                    conn.request("GET", path, headers=headers)
                    response = conn.getresponse()
                    body = response.read()
                    self.assertEqual(response.status, expected)
                    if expected == 200:
                        self.assertIn(str(child.pk).encode(), body)
                    else:
                        self.assertNotIn(str(child.pk).encode(), body)
                finally:
                    conn.close()

        verify(200)
        link.delete()
        verify(404)
        CentreAssignment.objects.create(user=user, centre=centre)
        verify(200)
