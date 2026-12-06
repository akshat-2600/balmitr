from django.core.management.base import BaseCommand, CommandError
from django.core.exceptions import ValidationError
from django.db import transaction

from accounts.models import FirebaseIdentity, User


class Command(BaseCommand):
    help = "Approve a verified Firebase signup after an administrator confirms the person's identity."

    def add_arguments(self, parser):
        parser.add_argument("request_id", help="Signup request UUID")
        parser.add_argument("--role", required=True, choices=User.Role.values)

    @transaction.atomic
    def handle(self, *args, **options):
        try:
            identity = FirebaseIdentity.objects.select_related("user").get(pk=options["request_id"])
        except (FirebaseIdentity.DoesNotExist, ValueError, ValidationError):
            raise CommandError("Signup request not found.")
        user = User.objects.select_for_update().get(pk=identity.user_id)
        if user.is_active:
            raise CommandError("Account is already active; use the administrative workflow for changes.")
        user.role = options["role"]
        user.is_active = True
        user.save(update_fields=["role", "is_active"])
        self.stdout.write(self.style.SUCCESS("Account approved. Centre access requires an explicit assignment."))
