"""Real DRF dispatch, authentication and database. No calls to external providers."""
import re
from datetime import timedelta
from importlib.util import find_spec
from io import StringIO
from pathlib import Path
from unittest import skipUnless
from uuid import uuid4

from django.core.cache import cache
from django.core.management import call_command
from django.test import SimpleTestCase, TestCase, override_settings
from django.urls import resolve
from django.utils import timezone
from rest_framework.schemas.generators import EndpointEnumerator
from rest_framework.test import APIClient

from accounts.models import CentreAssignment, User
from centres.models import Centre
from children.reports import process_queue

BASE = Path(__file__).resolve().parents[1]
PREFIX = "/api/v1/"
ROUTES = {path: set(methods) for path, *methods in (
    line.split() for line in (BASE / "config/v1_routes.txt").read_text().splitlines() if line.strip())}


class Contract(SimpleTestCase):
    def test_frozen_routes(self):
        for route, methods in ROUTES.items():
            with self.subTest(route=route):
                view = resolve(PREFIX + route.replace("{id}", str(uuid4()))).func
                actual = {m.upper() for m in view.cls.http_method_names if m not in ("head", "options")
                          and (m in view.actions if hasattr(view, "actions") else hasattr(view.cls, m))}
                self.assertEqual(actual, methods)

    def test_no_unlisted_routes(self):
        for path, method, _ in EndpointEnumerator().get_api_endpoints():
            if not path.startswith(PREFIX) or path == PREFIX or "{format}" in path:
                continue
            route = re.sub(r"\{[^}]+\}", "{id}", path[len(PREFIX):])
            self.assertIn(method, ROUTES.get(route, set()), route)

    def test_android_calls(self):
        root = BASE.parent / "android/app/src/main/java/org/balmitr/app/data"
        if not root.exists():
            self.skipTest("Android source required in checkout")
        calls = set()
        for path in root.rglob("*.kt"):
            for method, url in re.findall(r'@(GET|PUT|POST|PATCH|DELETE)\("([^"]+)"', path.read_text(encoding="utf8")):
                for resource in ("follow-up-tasks", "home-visits", "interventions", "referrals"):
                    route = url.replace("{resource}", resource)
                    self.assertIn(method, ROUTES.get(route, set()), route)
                    calls.add((method, route))
        self.assertGreater(len(calls), 30)

    def test_error_headers(self):
        response = self.client.get(PREFIX + "users/me/")
        self.assertEqual(response.status_code, 401)
        self.assertEqual(response["X-Error-Code"], "authentication_required")
        self.assertEqual(response["X-API-Version"], "1")


@skipUnless(find_spec("balmitr_ml"), "Install the ML package for the integration journey")
@override_settings(GROWTH_ASSESSMENT_ENABLED=True, RISK_PREVIEW_ENABLED=True, RECOMMENDATION_RULES_PATH="")
class Journey(TestCase):
    @override_settings(DEBUG=True)
    def test_seed_and_audit(self):
        log = StringIO()
        call_command("seed_integration", stdout=log)
        self.assertFalse(Centre.objects.exists())
        for _ in range(2):
            call_command("seed_integration", apply=True, stdout=log)
        self.assertEqual(Centre.objects.count(), 1)
        self.assertFalse(User.objects.filter(is_active=True).exists())
        call_command("audit_integration", explain=True, stdout=log)
        self.assertIn("duplicate_day_groups=0", log.getvalue())

    def test_worker_to_supervisor(self):
        cache.clear()
        self.addCleanup(cache.clear)
        centre = Centre.objects.create(name="Synthetic integration centre")
        today = timezone.localdate()
        scope = {"centre_id": str(centre.pk)}

        def login(role):
            client = APIClient()
            payload = dict(username=role, password=str(uuid4()))
            user = User.objects.create_user(**payload, role=role)
            assignment = CentreAssignment.objects.create(user=user, centre=centre)
            reply = client.post(PREFIX + "auth/login/", payload, format="json")
            self.assertEqual(reply.status_code, 200)
            client.credentials(HTTP_AUTHORIZATION="Bearer " + reply.data["access"])
            self.assertEqual(client.get(PREFIX + "users/me/").data["role"], role)
            return client, assignment

        worker, _ = login("aww")
        supervisor, assignment = login("supervisor")
        child = worker.post(PREFIX + "children/", dict(scope, client_uuid=str(uuid4()),
            name="Synthetic", date_of_birth=str(today - timedelta(days=365)), sex="F",
            guardian={"name": "Synthetic guardian", "locality": "Test"},
            consent={"status": "recorded", "notice_version": "draft-1"}), format="json")
        self.assertEqual(child.status_code, 201, child.data)
        pk = str(child.data["id"])
        url = PREFIX + "children/" + pk + "/"
        visit = worker.post(url + "measurements/", dict(client_uuid=str(uuid4()), measurement_date=str(today),
            weight_kg="9.00", length_height_cm="75.00", position="lying", oedema=False), format="json")
        self.assertEqual(visit.status_code, 201, visit.data)
        self.assertTrue(visit.data["assessment"]["ok"])
        risk = worker.get(url + "risk/")
        self.assertEqual(risk.data["method"], "rules")
        self.assertTrue(risk.data["model_version"])
        self.assertEqual(worker.get(url + "recommendations/")["X-Error-Code"], "service_unavailable")
        op = dict(operation_id=str(uuid4()), operation_type="CREATE", entity_type="follow_up_task",
                  entity_client_uuid=str(uuid4()), child_id=pk, payload_version=1,
                  payload=dict(reason="Synthetic", due_on=str(today)))
        for _ in range(2):
            response = worker.post(PREFIX + "sync/push/", dict(scope, operations=[op]), format="json")
            self.assertEqual(response.data["results"][0]["status"], "accepted")
        for resource, fields in [
            ("referrals", dict(reason="Test", destination="Synthetic")),
            ("home-visits", dict(visited_on=str(today), observations="Test", counselling="Test")),
            ("interventions", dict(occurred_on=str(today), description="Test")),
        ]:
            response = worker.post(PREFIX + resource + "/", dict(fields, child_id=pk), format="json")
            self.assertEqual(response.status_code, 201, response.data)
        for kind in ("child", "measurement", "follow_up_task", "referral", "home_visit", "intervention"):
            changes = worker.get(PREFIX + "sync/pull/", dict(scope, entity_type=kind))
            self.assertEqual(len(changes.data["changes"]), 1, kind)
        params = dict(scope, month=today.strftime("%Y-%m"))
        stats = PREFIX + "analytics/centres/"
        self.assertEqual(worker.get(stats, params)["X-Error-Code"], "access_denied")
        row = supervisor.get(stats, params).data["results"][0]
        self.assertEqual(row["coverage"]["percent"], 100)
        self.assertEqual(row["referrals"]["total"], 1)
        self.assertEqual(row["interventions"]["children"], 1)
        job = supervisor.post(PREFIX + "reports/", params, format="json")
        process_queue()
        link = PREFIX + "reports/" + job.data["id"] + "/download/"
        self.assertTrue(supervisor.get(link).content.startswith(b"%PDF-"))
        assignment.delete()
        self.assertEqual(supervisor.get(link).status_code, 404)
