from pathlib import Path
from tempfile import TemporaryDirectory

from django.core.management import call_command
from django.core.management.base import CommandError
from django.test import TestCase
from openpyxl import Workbook

from centres.models import DevelopmentBlock, DevelopmentBlockDistrict, District, State


class LGDImportTests(TestCase):
    def setUp(self):
        self.directory = TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.paths = {name: Path(self.directory.name) / f"{name}.xlsx" for name in ("states", "districts", "blocks")}
        self.write("states", ["State Code", "State Name (In English)", "State Name (In Local)", "State Version", "State or UT"], [1, "Example state", "उदाहरण", 1, "S"])
        self.write("districts", ["State Code", "District Code", "District Name(In English)"], [1, 10, "Example district"])
        self.write("blocks", ["State Code", "District Code", "Development Block Code", "Development Block Name (In English)", "Development Block Name (In Local)", " Development Block Version"], [1, 10, 100, "Example block", "", 2])

    def write(self, name, headers, values):
        workbook = Workbook()
        sheet = workbook.active
        sheet.append(["Synthetic LGD export"])
        sheet.append(headers)
        sheet.append(values)
        workbook.save(self.paths[name])
        workbook.close()

    def run_import(self, *args):
        call_command("import_lgd", *args, states=str(self.paths["states"]), districts=str(self.paths["districts"]), blocks=str(self.paths["blocks"]))

    def test_dry_run_has_no_writes(self):
        self.run_import()
        self.assertEqual(State.objects.count(), 0)

    def test_apply_is_idempotent_and_links_parent_codes(self):
        self.run_import("--apply")
        self.run_import("--apply")
        self.assertEqual((State.objects.count(), District.objects.count(), DevelopmentBlock.objects.count()), (1, 1, 1))
        self.assertEqual(DevelopmentBlock.objects.get(code="100").districts.get().state_id, "1")

    def test_block_can_belong_to_multiple_districts(self):
        workbook = Workbook()
        sheet = workbook.active
        sheet.append(["Synthetic districts"])
        sheet.append(["State Code", "District Code", "District Name(In English)"])
        sheet.append([1, 10, "District A"])
        sheet.append([1, 11, "District B"])
        workbook.save(self.paths["districts"])
        workbook.close()
        workbook = Workbook()
        sheet = workbook.active
        sheet.append(["Synthetic blocks"])
        sheet.append(["State Code", "District Code", "Development Block Code", "Development Block Name (In English)", "Development Block Name (In Local)", "Development Block Version"])
        sheet.append([1, 10, 100, "Example block", "", 2])
        sheet.append([1, 11, 100, "Example block", "", 2])
        workbook.save(self.paths["blocks"])
        workbook.close()
        self.run_import("--apply")
        self.run_import("--apply")
        self.assertEqual(DevelopmentBlock.objects.count(), 1)
        self.assertEqual(DevelopmentBlockDistrict.objects.count(), 2)

    def test_cross_state_mapping_requires_explicit_acknowledgement(self):
        for name, headers, rows in (
            ("states", ["State Code", "State Name (In English)", "State Name (In Local)", "State Version", "State or UT"], [[1, "State A", "", 1, "S"], [2, "State B", "", 1, "S"]]),
            ("districts", ["State Code", "District Code", "District Name(In English)"], [[1, 10, "District A"], [2, 20, "District B"]]),
            ("blocks", ["State Code", "District Code", "Development Block Code", "Development Block Name (In English)", "Development Block Name (In Local)", "Development Block Version"], [[1, 10, 100, "Example block", "", 2], [2, 20, 100, "Example block", "", 2]]),
        ):
            workbook = Workbook()
            sheet = workbook.active
            sheet.append(["Synthetic data"])
            sheet.append(headers)
            for row in rows:
                sheet.append(row)
            workbook.save(self.paths[name])
            workbook.close()
        self.run_import()
        with self.assertRaises(CommandError):
            self.run_import("--apply")
        self.assertFalse(State.objects.exists())
        self.run_import("--apply", "--allow-cross-state")
        self.assertEqual(DevelopmentBlockDistrict.objects.count(), 2)

    def test_missing_parent_rejects_before_writes(self):
        self.write("blocks", ["State Code", "District Code", "Development Block Code", "Development Block Name (In English)", "Development Block Name (In Local)", "Development Block Version"], [1, 999, 100, "Example block", "", 2])
        with self.assertRaises(CommandError):
            self.run_import("--apply")
        self.assertFalse(State.objects.exists())

    def test_missing_header_rejected(self):
        self.write("states", ["Wrong code", "State Name (In English)"], [1, "Example state"])
        with self.assertRaises(CommandError):
            self.run_import()
