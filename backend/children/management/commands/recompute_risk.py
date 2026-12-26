from uuid import UUID

from django.conf import settings
from django.core.management.base import BaseCommand, CommandError
from django.db import transaction

from children.risk_service import RiskUnavailable, eligible_children, risk_for
from children.models import RiskAssessment
from children.care_service import schedule_follow_up
from children.risk_registry import REGISTRY


class Command(BaseCommand):
    help = "Recompute provisional screening results for one development centre."

    def add_arguments(self, parser):
        parser.add_argument("--centre", required=True, type=UUID)
        parser.add_argument("--apply", action="store_true")
        parser.add_argument("--synthetic-follow-ups", action="store_true",
                            help="Allow placeholder scheduling for a synthetic development centre only.")
        parser.add_argument("--experiment", choices=tuple(REGISTRY), help="Compare a pinned research model offline")

    @transaction.atomic
    def handle(self, *args, **options):
        if not getattr(settings, "RISK_PREVIEW_ENABLED", False):
            raise CommandError("Risk preview is disabled.")
        centre = options["centre"]
        synthetic = options["synthetic_follow_ups"]
        if synthetic and not settings.DEBUG:
            raise CommandError("Synthetic follow-ups require development settings.")
        queryset = eligible_children().filter(centre_id=centre)
        count = 0
        try:
            for child in queryset.iterator(chunk_size=50):
                result = risk_for(child, persist=options["apply"], experiment=options["experiment"])
                if options["apply"]:
                    schedule_follow_up(child, result["level"], synthetic=synthetic)
                count += 1
        except RiskUnavailable as exc:
            raise CommandError("Enable development preview and install the growth package.") from exc
        except (ImportError, OSError, ValueError) as exc:
            raise CommandError("Check the installed follow-up package and scheduling rules.") from exc
        if options["apply"]:
            RiskAssessment.objects.filter(child__centre_id=centre).exclude(
                child_id__in=queryset.values("pk")).delete()
        self.stdout.write(f"Eligible children: {count}. Applied: {options['apply']}.")
