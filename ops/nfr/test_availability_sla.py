"""NFR-09 & NFR-10: Availability SLA calculation verification."""

import json
import pathlib
import subprocess
import sys
import tempfile
import unittest

REPO_ROOT = pathlib.Path(__file__).resolve().parents[2]
PROBE = REPO_ROOT / "ops" / "payments" / "availability_probe.py"


class TestAvailabilitySlaNfr(unittest.TestCase):

    def test_nfr09_monthly_uptime_99_5_percent_passes(self):
        with tempfile.TemporaryDirectory() as tmp:
            log_path = pathlib.Path(tmp) / "availability.jsonl"
            report_path = pathlib.Path(tmp) / "report.json"
            # 1000 samples: 996 up, 4 down => 99.6% >= 99.5%
            lines = []
            for i in range(1000):
                status = i < 996
                lines.append(json.dumps({
                    "time": f"2026-11-01T{i // 60:02d}:{i % 60:02d}:00+00:00",
                    "up": status,
                    "statusCode": 200 if status else 503,
                }))
            log_path.write_text("\n".join(lines) + "\n", encoding="utf-8")

            res = subprocess.run(
                [sys.executable, str(PROBE), "--log", str(log_path), "--summary-month", "2026-11", "--report", str(report_path)],
                capture_output=True, text=True, check=False
            )
            self.assertEqual(res.returncode, 0, res.stderr)
            report = json.loads(report_path.read_text(encoding="utf-8"))
            self.assertGreaterEqual(report["observedAvailabilityPercent"], 99.5)


if __name__ == "__main__":
    unittest.main()
