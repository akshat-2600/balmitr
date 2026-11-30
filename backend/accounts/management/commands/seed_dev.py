from django.conf import settings
from django.core.management.base import BaseCommand, CommandError


class Command(BaseCommand):
    help = "Development seed placeholder; does not create users or child records."

    def handle(self, *args, **options):
        if not settings.DEBUG:
            raise CommandError("Development seed is unavailable when DEBUG is false.")
        self.stdout.write("No seed records defined; awaiting approved models and synthetic fixtures.")
