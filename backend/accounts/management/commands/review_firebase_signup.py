from django.core.exceptions import ValidationError
from django.core.management.base import BaseCommand, CommandError

from accounts.models import FirebaseIdentity


class Command(BaseCommand):
    help = "Show a signup's claimed verified contact to an authorised operator for manual review."

    def add_arguments(self, parser):
        parser.add_argument("request_id", help="Signup request UUID")

    def handle(self, *args, **options):
        try:
            identity = FirebaseIdentity.objects.select_related("user").get(pk=options["request_id"])
        except (FirebaseIdentity.DoesNotExist, ValueError, ValidationError):
            raise CommandError("Signup request not found.")
        user = identity.user
        self.stdout.write(f"Email: {user.email or '(none)'}")
        self.stdout.write(f"Phone: {user.phone or '(none)'}")
        self.stdout.write(f"Active: {user.is_active}; role: {user.role or '(none)'}")
