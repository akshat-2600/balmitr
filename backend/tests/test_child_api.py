import uuid
from datetime import timedelta

from django.contrib.auth import get_user_model
from django.test import TestCase
from django.urls import reverse
from django.utils import timezone
from rest_framework.test import APIClient

from accounts.models import CentreAssignment
from centres.models import Centre
from children.models import Child, ConsentEvent, Guardian


class ChildApiTests(TestCase):
    def setUp(self):
        users = get_user_model()
        self.worker = users.objects.create_user(username="worker", role="aww")
        self.supervisor = users.objects.create_user(username="supervisor", role="supervisor")
        self.centre = Centre.objects.create(name="Assigned")
        self.other = Centre.objects.create(name="Other")
        CentreAssignment.objects.create(user=self.worker, centre=self.centre)
        CentreAssignment.objects.create(user=self.supervisor, centre=self.centre)
        self.client = APIClient()
        self.client.force_authenticate(self.worker)
        self.payload = {
            "client_uuid": str(uuid.uuid4()), "centre_id": str(self.centre.pk),
            "name": "Example", "date_of_birth": str(timezone.localdate() - timedelta(days=365)),
            "sex": "F", "guardian": {"name": "Example Guardian", "locality": "Example"},
            "consent": {"status": "recorded", "notice_version": "draft-1"},
        }

    def create_child(self):
        return self.client.post(reverse("child-list"), self.payload, format="json")

    def test_stale_version_cannot_replace_child_or_guardian(self):
        created = self.create_child()
        url = reverse("child-detail", args=[created.data["id"]])
        payload = {k: v for k, v in self.payload.items() if k != "centre_id"}
        payload.update(version=1, name="First edit")
        self.assertEqual(self.client.put(url, payload, format="json").status_code, 200)
        payload.update(name="Stale edit", guardian={"name": "Stale guardian"})
        self.assertEqual(self.client.put(url, payload, format="json").status_code, 409)
        current = self.client.get(url).data
        self.assertEqual(current["name"], "First edit")
        self.assertEqual(current["guardian"]["name"], "Example Guardian")
        self.assertEqual(current["version"], 2)

    def test_create_and_update_persists_guardian_and_consent(self):
        result = self.create_child()
        self.assertEqual(result.status_code, 201)
        self.assertEqual(result.data["guardian"]["name"], "Example Guardian")
        self.assertEqual(result.data["consent"]["status"], "recorded")
        self.assertIsNotNone(result.data["consent"]["recorded_at"])
        payload = {k: v for k, v in self.payload.items() if k != "centre_id"}
        payload["name"] = "Changed"
        updated = self.client.put(reverse("child-detail", args=[result.data["id"]]), payload, format="json")
        self.assertEqual(updated.status_code, 200)
        self.assertEqual(updated.data["version"], 2)
        self.assertEqual(Child.objects.get(pk=result.data["id"]).updated_by, self.worker)

    def test_scope_prevents_read_and_write_across_centres(self):
        self.payload["centre_id"] = str(self.other.pk)
        self.assertEqual(self.create_child().status_code, 400)
        other = Child.objects.create(centre=self.other, name="Hidden", date_of_birth=timezone.localdate(), sex="M")
        self.assertEqual(self.client.get(reverse("child-detail", args=[other.pk])).status_code, 404)
        self.assertEqual(self.client.get(reverse("child-list")).data["count"], 0)

    def test_deleted_feed_is_scoped_and_contains_only_tombstones(self):
        visible = Child.objects.create(centre=self.centre, name="Visible", date_of_birth=timezone.localdate(), sex="F", deleted_at=timezone.now())
        Child.objects.create(centre=self.centre, name="Active", date_of_birth=timezone.localdate(), sex="F")
        hidden = Child.objects.create(centre=self.other, name="Hidden", date_of_birth=timezone.localdate(), sex="M", deleted_at=timezone.now())
        url = reverse("child-deleted")
        result = self.client.get(url, {"centre_id": str(self.centre.pk)})
        self.assertEqual(result.status_code, 200)
        self.assertEqual([row["client_uuid"] for row in result.data["results"]], [str(visible.client_uuid)])
        self.assertEqual(set(result.data["results"][0]), {"client_uuid", "deleted_at"})
        self.assertIsNone(result.data["next_after"])
        self.assertEqual(self.client.get(url, {"centre_id": str(self.other.pk)}).status_code, 400)
        self.assertEqual(self.client.get(url, {"centre_id": "invalid"}).status_code, 400)
        self.assertEqual(self.client.get(url, {"centre_id": str(self.centre.pk), "after": str(visible.client_uuid)}).data["results"], [])
        self.assertNotEqual(hidden.client_uuid, visible.client_uuid)

    def test_deleted_feed_paginates_with_stable_cursor(self):
        for number in range(201):
            Child.objects.create(centre=self.centre, name="Synthetic", date_of_birth=timezone.localdate(), sex="F", deleted_at=timezone.now(), client_uuid=uuid.UUID(int=number + 1))
        url = reverse("child-deleted")
        first = self.client.get(url, {"centre_id": str(self.centre.pk)}).data
        self.assertEqual(len(first["results"]), 200)
        second = self.client.get(url, {"centre_id": str(self.centre.pk), "after": first["next_after"]}).data
        self.assertEqual(len(second["results"]), 1)
        self.assertIsNone(second["next_after"])
        self.assertNotEqual(first["results"][-1]["client_uuid"], second["results"][0]["client_uuid"])

    def test_revoked_worker_loses_tombstone_access_and_supervisor_can_read(self):
        child = Child.objects.create(centre=self.centre, name="Synthetic", date_of_birth=timezone.localdate(), sex="F", deleted_at=timezone.now())
        url = reverse("child-deleted")
        params = {"centre_id": str(self.centre.pk)}
        self.assertEqual(self.client.get(url, params).status_code, 200)
        CentreAssignment.objects.filter(user=self.worker, centre=self.centre).delete()
        self.assertEqual(self.client.get(url, params).status_code, 400)
        self.client.force_authenticate(self.supervisor)
        result = self.client.get(url, params)
        self.assertEqual(result.status_code, 200)
        self.assertEqual(result.data["results"][0]["client_uuid"], str(child.client_uuid))
        self.client.force_authenticate(user=None)
        self.assertEqual(self.client.get(url, params).status_code, 401)

    def test_supervisor_read_only_and_pagination_search(self):
        self.assertEqual(self.create_child().status_code, 201)
        self.client.force_authenticate(self.supervisor)
        result = self.client.get(reverse("child-list"), {"search": "Example", "page_size": 1})
        self.assertEqual(result.status_code, 200)
        self.assertEqual(result.data["count"], 1)
        self.assertEqual(self.create_child().status_code, 403)

    def test_validation_and_duplicate_do_not_partially_write(self):
        self.payload["date_of_birth"] = str(timezone.localdate() + timedelta(days=1))
        self.assertEqual(self.create_child().status_code, 400)
        self.payload["date_of_birth"] = str(timezone.localdate())
        self.payload["consent"] = {"status": "recorded"}
        self.assertEqual(self.create_child().status_code, 400)
        self.payload["consent"] = {"status": "recorded", "notice_version": "draft-1"}
        self.assertEqual(self.create_child().status_code, 201)
        self.payload["client_uuid"] = str(uuid.uuid4())
        self.assertEqual(self.create_child().status_code, 400)
        self.assertEqual(Child.objects.count(), 1)
        self.assertEqual(Guardian.objects.count(), 1)

    def test_identical_registration_retry_returns_original(self):
        first = self.create_child()
        retry = self.create_child()
        self.assertEqual(first.status_code, 201)
        self.assertEqual(retry.status_code, 200)
        self.assertEqual(first.data["id"], retry.data["id"])
        self.assertEqual(Child.objects.count(), 1)
        self.assertEqual(ConsentEvent.objects.count(), 1)

    def test_anonymous_cannot_access(self):
        self.client.force_authenticate(user=None)
        self.assertEqual(self.client.get(reverse("child-list")).status_code, 401)

    def test_operation_id_collision_and_consent_history(self):
        created = self.create_child()
        self.assertEqual(created.status_code, 201)
        self.payload["name"] = "Different child"
        self.assertEqual(self.create_child().status_code, 400)
        payload = {k: v for k, v in self.payload.items() if k != "centre_id"}
        payload["consent"] = {"status": "withdrawn"}
        response = self.client.put(reverse("child-detail", args=[created.data["id"]]), payload, format="json")
        self.assertEqual(response.status_code, 200)
        child = Child.objects.get(pk=created.data["id"])
        self.assertEqual(child.consent_status, "withdrawn")
        self.assertEqual(list(ConsentEvent.objects.filter(child=child).order_by("id").values_list("status", flat=True)), ["recorded", "withdrawn"])
        history = self.client.get(reverse("child-consent-history", args=[child.pk]))
        self.assertEqual(history.status_code, 200)
        self.assertEqual([event["status"] for event in history.data], ["recorded", "withdrawn"])

    def test_unknown_input_and_unprivileged_role_are_rejected(self):
        self.payload["access_active"] = True
        self.assertEqual(self.create_child().status_code, 400)
        caregiver = get_user_model().objects.create_user(username="caregiver", role="caregiver")
        self.client.force_authenticate(caregiver)
        self.assertEqual(self.client.get(reverse("child-list")).status_code, 403)

    def test_token_login_registration_retry_and_history(self):
        self.worker.set_password("test-only-password")
        self.worker.save()
        self.client.force_authenticate(user=None)
        login = self.client.post(reverse("login"), {"username": "worker", "password": "test-only-password"}, format="json")
        self.assertEqual(login.status_code, 200)
        self.client.credentials(HTTP_AUTHORIZATION="Bearer " + login.data["access"])
        profile = self.client.get(reverse("current-user"))
        self.assertEqual(profile.data["id"], self.worker.pk)
        self.assertEqual(len(self.client.get(reverse("centre-list")).data), 1)
        created = self.create_child()
        self.assertEqual(created.status_code, 201)
        self.assertEqual(self.create_child().status_code, 200)
        self.assertEqual(self.client.get(reverse("child-list")).data["count"], 1)
        self.assertEqual(self.client.get(reverse("child-consent-history", args=[created.data["id"]])).status_code, 200)
