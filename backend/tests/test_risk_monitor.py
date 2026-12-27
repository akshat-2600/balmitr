import json
from unittest import TestCase

from maintenance.risk_monitor import summary


class MonitorTests(TestCase):
    def test_no_samples(self):
        self.assertIsNone(summary(["unrelated"])["mean_ms"])

    def test_aggregates_only(self):
        prefix = "private-id risk method=rules version=0.1.0-provisional experimental_version=none "
        report = summary([prefix + "shadow=cached package=0.6.0 ms=1.00",
                          prefix + "shadow=disagree package=0.6.0 ms=4.00",
                          prefix + "shadow=off package=0.6.0 ms=6.00",
                          "risk unavailable error=ValueError ms=2.00"])
        self.assertNotIn("private-id", json.dumps(report))
        self.assertEqual(report, dict(predictions=2, cached=1, failures=1, shadow_disagree=1,
                                      shadow_unavailable=0, mean_ms=5, max_ms=6))
