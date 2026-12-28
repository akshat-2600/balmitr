import hashlib
from pathlib import Path
import tempfile
from unittest import TestCase
from unittest.mock import patch

from deploy.fetch_snapshot import fetch


class SnapshotTransferTests(TestCase):
    stamp = "20270131T021500Z"

    @patch("deploy.fetch_snapshot.subprocess.run")
    def test_binary_transfer_and_no_overwrite(self, run):
        data = b"SELECT 1;\r\n"
        digest = hashlib.sha256(data).hexdigest().encode()
        def send(command, stdout, check):
            stdout.write(digest if command[-1].endswith(".sha256") else data)
        run.side_effect = send
        with tempfile.TemporaryDirectory() as folder:
            result = fetch(["ssh"], self.stamp, Path(folder))
            self.assertEqual(result.read_bytes(), data)
            with self.assertRaises(FileExistsError):
                fetch(["ssh"], self.stamp, Path(folder))

    @patch("deploy.fetch_snapshot.subprocess.run")
    def test_refuses_bad_timestamp_or_corrupt_download(self, run):
        with tempfile.TemporaryDirectory() as folder:
            with self.assertRaises(ValueError):
                fetch(["ssh"], "../bad", Path(folder))
            run.assert_not_called()
            run.side_effect = lambda command, stdout, check: stdout.write(b"wrong")
            with self.assertRaisesRegex(ValueError, "checksum"):
                fetch(["ssh"], self.stamp, Path(folder))
            self.assertEqual(list(Path(folder).iterdir()), [])
