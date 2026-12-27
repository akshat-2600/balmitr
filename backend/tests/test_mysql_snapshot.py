from subprocess import CompletedProcess
from unittest import TestCase
from unittest.mock import patch

from maintenance.mysql_snapshot import check_tables


def reply(data):
    return CompletedProcess([], 0, stdout=data.encode())


class SnapshotChecks(TestCase):
    @patch("maintenance.mysql_snapshot.subprocess.run")
    def test_checks_every_table_using_mysql(self, run):
        run.side_effect = [reply("a\nb\n"), reply("verify_snapshot.b\tcheck\tstatus\tOK\n"
                                                 "verify_snapshot.a\tcheck\tstatus\tOK\n")]
        self.assertEqual(check_tables(["mysql"]), 2)
        self.assertEqual(run.call_args.kwargs["input"], b"CHECK TABLE `a`, `b`;")

    @patch("maintenance.mysql_snapshot.subprocess.run")
    def test_missing_or_failed_results_even_with_zero_exit_code(self, run):
        for text in ("", "verify_snapshot.a\tcheck\terror\tCorrupt\n",
                     "verify_snapshot.b\tcheck\tstatus\tOK\n", "unexpected"):
            with self.subTest(text=text), self.assertRaises(RuntimeError):
                run.side_effect = [reply("a\n"), reply(text)]
                check_tables(["mysql"])

    @patch("maintenance.mysql_snapshot.subprocess.run")
    def test_rejects_empty_or_unexpected_inventory(self, run):
        for text in ("", "bad;name\n"):
            with self.subTest(text=text), self.assertRaises(RuntimeError):
                run.side_effect = [reply(text)]
                check_tables(["mysql"])
