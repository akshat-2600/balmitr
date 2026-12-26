from django.core.management.base import BaseCommand, CommandError
from django.utils import timezone

from children.reminders import dispatch


class Command(BaseCommand):
    help = "Count eligible devices. Pass --apply to send generic follow-up reminders."

    def add_arguments(self, parser):
        parser.add_argument("--apply", action="store_true")
        parser.add_argument("--user-id", type=int, help="Limit to one AWW's devices.")

    def handle(self, *args, **options):
        now = timezone.now()
        counts = dispatch(now, timezone.localdate(now), apply=options["apply"], user_id=options["user_id"])
        mode = "send" if options["apply"] else "dry-run"
        self.stdout.write(mode + " " + " ".join(f"{key}={n}" for key, n in counts.items()))
        if counts["failed"]:
            raise CommandError("FCM delivery attempts failed. Check configuration and retry later.")
