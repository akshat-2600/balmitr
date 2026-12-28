import unittest
from unittest.mock import patch

from deploy.duckdns_update import update


class UpdateTests(unittest.TestCase):
    @patch("deploy.duckdns_update.subprocess.run")
    def test_ipv4_and_private_token(self, run):
        run.return_value.returncode = 0
        run.return_value.stdout = "OK\n"
        self.assertTrue(update("synthetic-token"))
        argv = run.call_args.args[0]
        self.assertIn("--ipv4", argv)
        self.assertNotIn("synthetic-token", " ".join(argv))
        self.assertIn("domains=balmitr&token=synthetic-token&ip=", run.call_args.kwargs["input"])

    @patch("deploy.duckdns_update.subprocess.run")
    def test_failure(self, run):
        for code, reply in [(0, "KO"), (22, "OK"), (0, "")]:
            run.return_value.returncode = code
            run.return_value.stdout = reply
            self.assertFalse(update("synthetic-token"))

    @patch("deploy.duckdns_update.subprocess.run")
    def test_no_request_with_empty_token(self, run):
        with self.assertRaises(ValueError):
            update("")
        run.assert_not_called()
