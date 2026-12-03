from django.core.management.base import BaseCommand, CommandError
from django.db import transaction

from centres.lgd import LGDDataError, read_lgd
from centres.models import DevelopmentBlock, DevelopmentBlockDistrict, District, State


class Command(BaseCommand):
    help = "Validate LGD state, district and development-block XLSX exports; use --apply to import."

    def add_arguments(self, parser):
        parser.add_argument("--states", required=True)
        parser.add_argument("--districts", required=True)
        parser.add_argument("--blocks", required=True)
        parser.add_argument("--apply", action="store_true", help="Write validated rows in one database transaction.")
        parser.add_argument("--allow-cross-state", action="store_true", help="Explicitly accept and preserve cross-state block mappings after source review.")

    def handle(self, *args, **options):
        try:
            states, districts, blocks, links, cross_state = read_lgd(options["states"], options["districts"], options["blocks"])
        except LGDDataError as exc:
            raise CommandError(str(exc)) from exc
        self.stdout.write(f"Validated {len(states)} states, {len(districts)} districts, {len(blocks)} development blocks and {len(links)} block-district links.")
        for code, state_ids in sorted(cross_state.items()):
            affected = sorted(district for block, district in links if block == code)
            self.stderr.write(f"WARNING: block {code} spans state codes {', '.join(state_ids)} and district codes {', '.join(affected)}; verify with LGD.")
        if not options["apply"]:
            self.stdout.write("Dry run only: no database changes. Use --apply to import.")
            return
        if cross_state and not options["allow_cross_state"]:
            raise CommandError("Cross-state block mappings require source review and explicit --allow-cross-state; no data was written.")
        with transaction.atomic():
            for model, records in ((State, states), (District, districts), (DevelopmentBlock, blocks)):
                for code, fields in records.items():
                    model.objects.update_or_create(code=code, defaults=fields)
            for block, district in sorted(links):
                DevelopmentBlockDistrict.objects.get_or_create(block_id=block, district_id=district)
        self.stdout.write(self.style.SUCCESS("Import committed. Records missing from these files were not deleted."))
