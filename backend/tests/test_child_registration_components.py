from datetime import date
from unittest.mock import patch
from uuid import uuid4

from django.db import IntegrityError, transaction
from django.db.models.deletion import ProtectedError
from django.test import SimpleTestCase, TestCase

from centres.models import Centre
from children.models import Child, Guardian, GuardianChild
from children.serializers import ChildRegistrationInputSerializer


class RegistrationInputTests(SimpleTestCase):
    def payload(self):
        return {
            "client_uuid": str(uuid4()), "name": "Sample child", "date_of_birth": "2022-06-15",
            "sex": "F", "guardian": {"name": "Sample guardian"},
            "consent": {"status": "recorded", "notice_version": "v1"},
        }

    def validate(self, payload, today=date(2026, 6, 15)):
        with patch("children.serializers.timezone.localdate", return_value=today):
            serializer = ChildRegistrationInputSerializer(data=payload)
            serializer.is_valid()
        return serializer

    def test_valid_input(self):
        serializer = self.validate(self.payload())
        self.assertEqual(serializer.errors, {})
        self.assertEqual(serializer.validated_data["guardian"]["name"], "Sample guardian")

    def test_birth_date_boundaries(self):
        for value, valid in [("2026-06-16", False), ("2026-06-15", True),
                             ("2020-06-15", True), ("2020-06-14", False)]:
            with self.subTest(value=value):
                data = self.payload()
                data["date_of_birth"] = value
                self.assertEqual(not bool(self.validate(data).errors), valid)

    def test_leap_day_cutoff(self):
        data = self.payload()
        data["date_of_birth"] = "2018-02-28"
        self.assertFalse(self.validate(data, date(2024, 2, 29)).errors)
        data["date_of_birth"] = "2018-02-27"
        self.assertIn("date_of_birth", self.validate(data, date(2024, 2, 29)).errors)

    def test_missing_or_invalid_fields(self):
        for field, value in [("name", "  "), ("sex", "X"), ("client_uuid", "bad"),
                             ("guardian", {"name": " "}), ("consent", {"status": "recorded"}),
                             ("consent", {"status": "unknown"})]:
            with self.subTest(field=field, value=value):
                data = self.payload()
                data[field] = value
                self.assertIn(field, self.validate(data).errors)

    def test_pending_is_distinct_from_recorded(self):
        data = self.payload()
        data["consent"] = {"status": "pending"}
        self.assertFalse(self.validate(data).errors)

    def test_rejects_centre_and_guardian_access_assertions(self):
        data = self.payload()
        data["centre_id"] = str(uuid4())
        self.assertIn("centre_id", self.validate(data).errors)
        data = self.payload()
        data["guardian"]["access_active"] = True
        self.assertIn("access_active", self.validate(data).errors["guardian"])


class GuardianModelTests(TestCase):
    def test_guardian_links_are_unique_and_protected(self):
        centre = Centre.objects.create(name="Example centre")
        child = Child.objects.create(centre=centre, name="Example child", date_of_birth=date(2024, 1, 1), sex="F")
        guardian = Guardian.objects.create(name="Example guardian")
        link = GuardianChild.objects.create(child=child, guardian=guardian)
        self.assertFalse(link.access_active)
        self.assertEqual(list(guardian.children.all()), [child])
        with self.assertRaises(IntegrityError), transaction.atomic():
            GuardianChild.objects.create(child=child, guardian=guardian)
        with self.assertRaises(ProtectedError):
            guardian.delete()
        with self.assertRaises(ProtectedError):
            child.delete()
