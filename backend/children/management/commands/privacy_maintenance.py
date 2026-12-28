"""Minimise operational data. Never delete child histories or consent evidence."""
import json
from datetime import timedelta

from django.core.management import call_command
from django.core.management.base import BaseCommand, CommandError
from django.db import transaction
from django.utils import timezone

from accounts.models import DeviceToken
from children.models import CaregiverAccess, Child, Measurement


def coverage_export(total, measured):
    # No identifiers, filters, dates, small cells or derivable small complements.
    if min(measured, total - measured) < 10:
        return {"suppressed": True}
    return {"suppressed": False, "consenting_children": total, "ever_measured": measured}


class Command(BaseCommand):
    help = "Preview cleanup, apply approved operational retention, or export aggregate coverage."

    def add_arguments(self, parser):
        mode = parser.add_mutually_exclusive_group()
        mode.add_argument("--apply", action="store_true")
        mode.add_argument("--export", action="store_true")
        parser.add_argument("--device-days", type=int)

    @transaction.atomic
    def handle(self, *args, **options):
        if options["export"]:
            children = Child.objects.filter(
                deleted_at__isnull=True, centre__deleted_at__isnull=True,
                consent_status="recorded", consent_recorded_at__isnull=False,
            )
            visits = Measurement.objects.filter(deleted_at__isnull=True).values("child_id")
            self.stdout.write(json.dumps(coverage_export(children.count(), children.filter(pk__in=visits).count())))
            return
        days = options["device_days"]
        if days is None or not 30 <= days <= 3650:
            raise CommandError("Specify an approved --device-days between 30 and 3650")
        now = timezone.now()
        devices = DeviceToken.objects.filter(refreshed_at__lt=now - timedelta(days=days))
        codes = CaregiverAccess.objects.filter(expires_at__lte=now, redeemed_at=None, digest__isnull=False)
        self.stdout.write(f"apply={options['apply']} stale_devices={devices.count()} expired_codes={codes.count()}")
        if options["apply"]:
            devices.delete()
            codes.update(digest=None)
            call_command("flushexpiredtokens", verbosity=0)
