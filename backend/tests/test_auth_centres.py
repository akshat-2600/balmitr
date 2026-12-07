from django.contrib.auth import get_user_model
from django.test import TestCase, override_settings
from django.urls import reverse
from rest_framework.test import APIClient

from accounts.models import CentreAssignment
from centres.models import Centre


class AuthAndCentreTests(TestCase):
    def setUp(self):
        user_model = get_user_model()
        self.aww = user_model.objects.create_user(username="worker", password="test-password", role="aww")
        self.other = user_model.objects.create_user(username="other", password="test-password", role="aww")
        self.admin = user_model.objects.create_user(username="admin", password="test-password", role="admin")
        self.superuser = user_model.objects.create_superuser(username="root", password="test-password")
        self.centre = Centre.objects.create(name="First")
        self.other_centre = Centre.objects.create(name="Second")
        CentreAssignment.objects.create(user=self.aww, centre=self.centre)
        CentreAssignment.objects.create(user=self.admin, centre=self.centre)
        self.client = APIClient()

    def login(self, username):
        return self.client.post(reverse("login"), {"username": username, "password": "test-password"}, format="json")

    def test_login_refresh_rotation_and_logout(self):
        response = self.login("worker")
        self.assertEqual(response.status_code, 200)
        first_refresh = response.data["refresh"]
        refresh = self.client.post(reverse("refresh"), {"refresh": first_refresh}, format="json")
        self.assertEqual(refresh.status_code, 200)
        self.assertEqual(self.client.post(reverse("refresh"), {"refresh": first_refresh}, format="json").status_code, 401)
        self.client.credentials(HTTP_AUTHORIZATION=f"Bearer {refresh.data['access']}")
        self.assertEqual(self.client.post(reverse("logout"), {"refresh": refresh.data["refresh"]}, format="json").status_code, 204)
        self.client.credentials()
        self.assertEqual(self.client.post(reverse("refresh"), {"refresh": refresh.data["refresh"]}, format="json").status_code, 401)

    def test_logout_cannot_revoke_another_users_token(self):
        own = self.login("worker").data
        other = self.login("other").data
        self.client.credentials(HTTP_AUTHORIZATION=f"Bearer {own['access']}")
        self.assertEqual(self.client.post(reverse("logout"), {"refresh": other["refresh"]}, format="json").status_code, 400)
        self.client.credentials()
        self.assertEqual(self.client.post(reverse("refresh"), {"refresh": other["refresh"]}, format="json").status_code, 200)

    def test_worker_sees_only_assigned_centre_and_cannot_write(self):
        self.client.force_authenticate(self.aww)
        response = self.client.get(reverse("centre-list"))
        self.assertEqual(response.status_code, 200)
        self.assertEqual([item["id"] for item in response.data], [str(self.centre.pk)])
        self.assertEqual(self.client.get(reverse("centre-detail", args=[self.other_centre.pk])).status_code, 404)
        self.assertEqual(self.client.patch(reverse("centre-detail", args=[self.centre.pk]), {"name": "No"}, format="json").status_code, 403)
        self.assertEqual(self.client.get(reverse("centre-assignment-list")).status_code, 403)

    def test_supervisor_can_read_only_assigned_centres(self):
        supervisor = get_user_model().objects.create_user(
            username="supervisor", password="test-password", role="supervisor"
        )
        CentreAssignment.objects.create(user=supervisor, centre=self.centre)
        self.client.force_authenticate(supervisor)

        response = self.client.get(reverse("centre-list"))
        self.assertEqual(response.status_code, 200)
        self.assertEqual([item["id"] for item in response.data], [str(self.centre.pk)])
        self.assertEqual(self.client.get(reverse("centre-detail", args=[self.other_centre.pk])).status_code, 404)
        self.assertEqual(self.client.patch(
            reverse("centre-detail", args=[self.centre.pk]), {"name": "No"}, format="json"
        ).status_code, 403)
        self.assertEqual(self.client.get(reverse("centre-assignment-list")).status_code, 403)

    def test_admin_is_limited_to_assigned_centres(self):
        self.client.force_authenticate(self.admin)
        self.assertEqual(self.client.get(reverse("centre-detail", args=[self.other_centre.pk])).status_code, 404)
        self.assertEqual(self.client.post(reverse("centre-list"), {"name": "No"}, format="json").status_code, 403)
        self.assertEqual(self.client.patch(reverse("centre-detail", args=[self.centre.pk]), {"name": "Updated"}, format="json").status_code, 200)
        self.assertEqual(self.client.post(reverse("centre-assignment-list"), {"user_id": self.other.pk, "centre_id": str(self.other_centre.pk)}, format="json").status_code, 403)
        self.assertEqual(self.client.post(reverse("centre-assignment-list"), {"user_id": self.other.pk, "centre_id": str(self.centre.pk)}, format="json").status_code, 403)
        self.client.force_authenticate(self.superuser)
        self.assertEqual(self.client.post(reverse("centre-assignment-list"), {"user_id": self.other.pk, "centre_id": str(self.centre.pk)}, format="json").status_code, 201)
        self.assertEqual(self.client.post(reverse("centre-assignment-list"), {"user_id": self.other.pk, "centre_id": str(self.centre.pk)}, format="json").status_code, 400)

    def test_superuser_can_create_centre_and_caregiver_cannot_list(self):
        self.client.force_authenticate(self.superuser)
        self.assertEqual(self.client.post(reverse("centre-list"), {"name": "Third"}, format="json").status_code, 201)
        caregiver = get_user_model().objects.create_user(username="caregiver", password="test-password", role="caregiver")
        self.client.force_authenticate(caregiver)
        self.assertEqual(self.client.get(reverse("centre-list")).status_code, 403)

    def test_anonymous_and_invalid_login_denied(self):
        self.assertEqual(self.client.get(reverse("centre-list")).status_code, 401)
        self.assertEqual(self.client.post(reverse("login"), {"username": "worker", "password": "wrong"}, format="json").status_code, 401)

    def test_current_user_is_authenticated_and_server_supplied(self):
        self.assertEqual(self.client.get(reverse("current-user")).status_code, 401)
        self.client.force_authenticate(self.aww)
        result = self.client.get(reverse("current-user"))
        self.assertEqual(result.status_code, 200)
        self.assertEqual(result.data, {"id": self.aww.pk, "role": "aww", "is_superuser": False})

    def test_development_settings_accept_emulator_host(self):
        from config.settings.dev import ALLOWED_HOSTS
        with override_settings(ALLOWED_HOSTS=ALLOWED_HOSTS):
            response = self.client.get(reverse("firebase-exchange"), HTTP_HOST="10.0.2.2:8000")
        # The host is accepted; GET is simply not a supported method.
        self.assertEqual(response.status_code, 405)
