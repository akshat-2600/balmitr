from datetime import timedelta
from decimal import Decimal

from django.contrib.auth import get_user_model
from django.core.exceptions import ValidationError
from django.db import IntegrityError, transaction
from django.db.models.deletion import ProtectedError
from django.test import TestCase
from django.utils import timezone

from centres.models import Centre
from children.models import Child, Measurement


class InitialModelTests(TestCase):
    def setUp(self):
        self.user = get_user_model().objects.create_user(username="synthetic-worker", password="test-password")
        self.centre = Centre.objects.create(name="Synthetic centre")
        self.child = Child.objects.create(centre=self.centre, name="Synthetic child", date_of_birth=timezone.localdate() - timedelta(days=365), sex="F")

    def measurement(self, **overrides):
        values = {"child": self.child, "measurement_date": timezone.localdate(), "weight_kg": Decimal("9.00"), "length_height_cm": Decimal("75.00"), "position": "lying", "oedema": False, "measured_by": self.user}
        values.update(overrides)
        return Measurement(**values)

    def test_valid_measurement_and_protected_relations(self):
        item = self.measurement()
        item.full_clean()
        item.save()
        with self.assertRaises(ProtectedError):
            self.child.delete()
        with self.assertRaises(ProtectedError):
            self.centre.delete()

    def test_future_birth_and_measurement_dates_rejected(self):
        self.child.date_of_birth = timezone.localdate() + timedelta(days=1)
        with self.assertRaises(ValidationError):
            self.child.full_clean()
        with self.assertRaises(ValidationError):
            self.measurement(measurement_date=timezone.localdate() + timedelta(days=1)).full_clean()

    def test_measurement_before_birth_and_invalid_values(self):
        with self.assertRaises(ValidationError):
            self.measurement(measurement_date=self.child.date_of_birth - timedelta(days=1)).full_clean()
        with self.assertRaises(ValidationError):
            self.measurement(weight_kg=Decimal("0"), position="unknown").full_clean()

    def test_database_rejects_zero_weight(self):
        with self.assertRaises(IntegrityError), transaction.atomic():
            self.measurement(weight_kg=Decimal("0")).save()
