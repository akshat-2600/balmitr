from unittest.mock import patch

from django.core.management import call_command
from django.core.cache import cache
from django.test import TestCase, override_settings
from django.urls import reverse
from rest_framework.test import APIClient

from accounts.firebase_service import FirebaseNotConfigured, token_error_category, verify_firebase_token
from accounts.models import FirebaseIdentity, User


class FirebaseAuthTests(TestCase):
    def setUp(self):
        cache.clear()
        self.client = APIClient()
        self.url = reverse("firebase-exchange")
        self.claims = {"uid": "synthetic-uid", "email": "example@example.com", "email_verified": True,
                       "firebase": {"sign_in_provider": "google.com"}}

    def exchange(self, claims=None):
        with patch("accounts.views.verify_firebase_token", return_value=claims or self.claims):
            return self.client.post(self.url, {"id_token": "synthetic-token"}, format="json")

    def test_signup_is_inactive_and_roleless_then_approved(self):
        response = self.exchange()
        self.assertEqual(response.status_code, 202)
        self.assertNotIn("access", response.data)
        identity = FirebaseIdentity.objects.select_related("user").get(pk=response.data["request_id"])
        self.assertFalse(identity.user.is_active)
        self.assertEqual(identity.user.role, "")
        self.assertFalse(identity.user.has_usable_password())
        self.assertEqual(self.exchange().data["request_id"], response.data["request_id"])
        call_command("approve_firebase_user", response.data["request_id"], role="aww")
        approved = self.exchange()
        self.assertEqual(approved.status_code, 200)
        self.assertIn("access", approved.data)
        self.assertIn("refresh", approved.data)
        identity.user.refresh_from_db()
        self.assertEqual(identity.user.role, "aww")
        self.assertFalse(identity.user.centre_assignments.exists())

    def test_phone_signup(self):
        claims = {"uid": "phone-user", "phone_number": "+911234567890", "firebase": {"sign_in_provider": "phone"}}
        response = self.exchange(claims)
        self.assertEqual(response.status_code, 202)
        self.assertEqual(FirebaseIdentity.objects.get(pk=response.data["request_id"]).user.phone, claims["phone_number"])

    def test_invalid_provider_and_unverified_email(self):
        for changes in ({"email_verified": False}, {"firebase": {"sign_in_provider": "password"}}):
            claims = {**self.claims, **changes}
            self.assertEqual(self.exchange(claims).status_code, 401)
        self.assertFalse(FirebaseIdentity.objects.exists())

    def test_existing_email_is_not_automatically_linked(self):
        original = User.objects.create_user(username="existing", email=self.claims["email"], password="example-password", role="admin")
        response = self.exchange()
        identity = FirebaseIdentity.objects.get(pk=response.data["request_id"])
        self.assertNotEqual(identity.user_id, original.pk)
        self.assertFalse(identity.user.is_active)

    def test_provider_uids_are_case_sensitive(self):
        first = self.exchange({**self.claims, "uid": "IdentityA"})
        second = self.exchange({**self.claims, "uid": "identitya"})
        self.assertNotEqual(first.data["request_id"], second.data["request_id"])

    def test_invalid_token_and_unavailable_verifier_fail_closed(self):
        for error, status_code in [(ValueError("invalid"), 401), (FirebaseNotConfigured(), 503)]:
            with self.subTest(status_code=status_code):
                with patch("accounts.views.verify_firebase_token", side_effect=error):
                    self.assertEqual(self.client.post(self.url, {"id_token": "bad"}, format="json").status_code, status_code)
        self.assertFalse(FirebaseIdentity.objects.exists())

    def test_rejection_logging_does_not_expose_token_or_exception(self):
        with patch("accounts.views.verify_firebase_token", side_effect=ValueError("private provider detail")):
            with self.assertLogs("accounts.views", level="WARNING") as captured:
                response = self.client.post(self.url, {"id_token": "private-test-token"}, format="json")
        self.assertEqual(response.status_code, 401)
        self.assertIn("token verification rejected (ValueError; category=other)", captured.output[0])
        self.assertNotIn("private-test-token", captured.output[0])
        self.assertNotIn("private provider detail", captured.output[0])

    def test_error_category_never_returns_provider_message(self):
        for error, expected in [(ValueError("Token used too early, secret"), "clock_or_issued_in_future"),
                                (ValueError("Wrong audience, secret"), "audience"),
                                (ValueError("Unrecognised, secret"), "other")]:
            self.assertEqual(token_error_category(error), expected)

    def test_exchange_is_rate_limited(self):
        for _ in range(10):
            self.assertEqual(self.exchange().status_code, 202)
        self.assertEqual(self.exchange().status_code, 429)

    @override_settings(FIREBASE_PROJECT_ID="synthetic-project")
    def test_verifier_checks_revocation(self):
        with patch("accounts.firebase_service.firebase_admin.get_app", return_value="synthetic-app"):
            with patch("accounts.firebase_service.auth.verify_id_token", return_value=self.claims) as verify:
                self.assertEqual(verify_firebase_token("token"), self.claims)
        verify.assert_called_once_with("token", app="synthetic-app", check_revoked=True, clock_skew_seconds=30)
