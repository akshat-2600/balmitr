import time

from django.core.management.base import BaseCommand
from django.db import close_old_connections

from children.reports import process_queue


class Command(BaseCommand):
    help = "Render queued PDF reports and purge expired reports. Use --once for a single batch."

    def add_arguments(self, parser):
        parser.add_argument("--once", action="store_true")

    def handle(self, *args, **options):
        while True:
            close_old_connections()
            process_queue()
            if options["once"]:
                return
            time.sleep(1)
