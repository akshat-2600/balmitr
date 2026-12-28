import unittest
from pathlib import Path
from tempfile import TemporaryDirectory

from illustrate import STEMS, render


class ManualTests(unittest.TestCase):
    def test_rejects_missing_invalid_and_duplicate_images(self):
        with TemporaryDirectory() as temp:
            folder = Path(temp)
            with self.assertRaises(ValueError):
                render(folder)
            first = folder / "01-home.png"
            first.write_bytes(b"bad")
            with self.assertRaisesRegex(ValueError, "format"):
                render(folder)
            for stem in STEMS:
                (folder / f"{stem}.png").write_bytes(b"\x89PNG\r\n\x1a\nfixture")
            rendered = render(folder)
            self.assertEqual(rendered.count("<figure>"), 5)
            self.assertEqual(rendered.count("data:image/png;base64,"), 5)
            (folder / "01-home.jpg").write_bytes(b"duplicate")
            with self.assertRaisesRegex(ValueError, "Expected one"):
                render(folder)
