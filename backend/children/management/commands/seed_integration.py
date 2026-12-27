"""Create isolated, labelled records without granting access to existing accounts."""
from datetime import timedelta
from decimal import Decimal
from uuid import NAMESPACE_URL, uuid5

from django.conf import settings
from django.core.management.base import BaseCommand, CommandError
from django.db import transaction
from django.utils import timezone

from accounts.models import CentreAssignment, User
from centres.models import Centre
from children.measurement_services import record_measurement
from children.models import FollowUpTask, HomeVisit, Intervention, Referral
from children.services import register_child


def stable(label):
    return uuid5(NAMESPACE_URL, "balmitr/synthetic/week13/" + label)


class Command(BaseCommand):
    help = "Create a dedicated synthetic centre and inactive fixture accounts once."

    def add_arguments(self, parser):
        parser.add_argument("--apply", action="store_true")

    @transaction.atomic
    def handle(self, *args, **options):
        if not options["apply"]:
            self.stdout.write("Dry run. Would add one synthetic centre, two inactive accounts and four children.")
            return
        if not settings.DEBUG or not settings.GROWTH_ASSESSMENT_ENABLED:
            raise CommandError("Requires a development database with growth enabled.")
        if Centre.objects.filter(pk=stable("centre")).exists():
            self.stdout.write("Synthetic centre already exists. Nothing changed.")
            return
        names = ["synthetic-week13-aww", "synthetic-week13-supervisor"]
        if User.objects.filter(username__in=names).exists():
            raise CommandError("Fixture account name in use.")
        centre = Centre.objects.create(id=stable("centre"), name="[SYNTHETIC] Week 13", locality="Test")
        actor = User.objects.create_user(names[0], role="aww", is_active=False)
        supervisor = User.objects.create_user(names[1], role="supervisor", is_active=False)
        for user in (actor, supervisor):
            CentreAssignment.objects.create(centre=centre, user=user)
        today = timezone.localdate()
        for i in range(4):
            child = register_child(centre=centre, actor=actor, data=dict(
                client_uuid=stable(f"child-{i}"), name=f"[SYNTHETIC] Child {i}", sex="FM"[i % 2],
                date_of_birth=today - timedelta(days=365),
                guardian={"name": f"[SYNTHETIC] Guardian {i}"},
                consent={"status": "recorded", "notice_version": "synthetic-only"}))
            if i == 3:
                continue
            record_measurement(child=child, actor=actor, data=dict(
                client_uuid=stable(f"visit-{i}"), measurement_date=today, position="lying", oedema=False,
                weight_kg=Decimal(8 + i), length_height_cm=Decimal(75), muac_mm=None))
            common = dict(child=child, created_by=actor)
            FollowUpTask.objects.create(**common, due_on=today, reason="[SYNTHETIC] Review",
                                       completed_on=today if i == 0 else None)
            if i == 0:
                HomeVisit.objects.create(**common, visited_on=today, observations="[SYNTHETIC]",
                                         counselling="[SYNTHETIC]")
                Intervention.objects.create(**common, occurred_on=today, description="[SYNTHETIC]")
                Referral.objects.create(**common, reason="[SYNTHETIC]", destination="[SYNTHETIC]")
        self.stdout.write(f"Synthetic centre {centre.pk} created. Expected coverage 3/4.")
