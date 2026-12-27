"""Read-only integrity and execution-plan checks. No patient records in output."""
from datetime import datetime, timezone as tz

from django.core.management.base import BaseCommand, CommandError
from django.db.models import Count, F, Q
from django.utils import timezone

from children.models import Child, FollowUpTask, Measurement, Referral


class Command(BaseCommand):
    help = "Count consistency violations and optionally explain frequent queries."

    def add_arguments(self, parser):
        parser.add_argument("--explain", action="store_true")

    def handle(self, *args, **options):
        visits = Measurement.objects.filter(deleted_at=None)
        active = Child.objects.filter(deleted_at=None)
        checks = {
            "active_child_in_deleted_centre": active.filter(centre__deleted_at__isnull=False),
            "invalid_sex": active.exclude(sex__in=Child.Sex.values),
            "missing_consent_timestamp": Child.objects.filter(
                deleted_at=None, consent_status="recorded", consent_recorded_at=None),
            "invalid_visit_date": visits.filter(Q(measurement_date__lt=F("child__date_of_birth")) |
                                               Q(measurement_date__gt=timezone.localdate())),
            "duplicate_day_groups": visits.values("child_id", "measurement_date").annotate(
                n=Count("id")).filter(n__gt=1),
            "invalid_referral_state": Referral.objects.filter(deleted_at=None).exclude(status__in=Referral.Status.values),
            "future_completion": FollowUpTask.objects.filter(deleted_at=None, completed_on__gt=timezone.localdate()),
        }
        total = 0
        for label, query in checks.items():
            count = query.count()
            self.stdout.write(f"{label}={count}")
            total += count
        if options["explain"]:
            centre = Child.objects.filter(deleted_at=None).values_list("centre_id", flat=True).first()
            if not centre:
                raise CommandError("Seed a synthetic centre before collecting plans.")
            children = Child.objects.filter(centre_id=centre, deleted_at=None, consent_status="recorded")
            start = timezone.localdate().replace(day=1)
            for name, query in {
                "delta": children.order_by("updated_at", "id")[:51],
                "visits": visits.filter(child__in=children, measurement_date__gte=start),
                "due": FollowUpTask.objects.filter(child__in=children, deleted_at=None, due_on__gte=start),
                "referrals": Referral.objects.filter(child__in=children, deleted_at=None,
                    created_at__gte=datetime(start.year, start.month, 1, tzinfo=tz.utc)),
            }.items():
                self.stdout.write(name + "\n" + query.explain())
        if total:
            raise CommandError("Consistency review required.")
