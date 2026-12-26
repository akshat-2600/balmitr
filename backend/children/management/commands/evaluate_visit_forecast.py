"""Load a pinned numeric model in a one-shot development container."""
from pathlib import Path
from uuid import UUID

from django.conf import settings
from django.core.management.base import BaseCommand, CommandError

from children.risk_service import current_history, eligible_children

MODEL_PATH = Path("/run/forecast.json")


class Command(BaseCommand):
    help = "Run a research forecast in shadow mode. No changes to risk records."

    def add_arguments(self, parser):
        parser.add_argument("--centre", type=UUID, required=True)
        parser.add_argument("--sha256", required=True)

    def handle(self, *args, **options):
        if not getattr(settings, "RISK_PREVIEW_ENABLED", False):
            raise CommandError("Development preview required")
        try:
            from balmitr_ml.visit_forecast import read_model, predict
            with MODEL_PATH.open("rb") as stream:
                model = read_model(stream.read(4097), options["sha256"])
        except (ImportError, OSError, ValueError, OverflowError) as exc:
            raise CommandError("Missing or invalid model or growth package") from exc
        scored = skipped = 0
        for child in eligible_children().filter(centre_id=options["centre"]).iterator(chunk_size=50):
            history = current_history(child)
            if not history or predict(model, history[-1][1]) is None:
                skipped += 1
            else:
                scored += 1
        self.stdout.write(f"Experimental {model['version']} | scored {scored} | skipped {skipped}")
        if not scored:
            raise CommandError("No eligible current measurements with all three indicators")
