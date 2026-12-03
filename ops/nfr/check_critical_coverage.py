"""NFR-28: Enforce >= 70% JaCoCo line coverage on critical backend modules."""

import pathlib
import sys
import xml.etree.ElementTree as ET

JACOCO_XML = pathlib.Path(__file__).resolve().parents[2] / "backend" / "target" / "site" / "jacoco" / "jacoco.xml"
CRITICAL_CLASSES = (
    "com/olp/service/AuthService",
    "com/olp/service/OtpAuthService",
    "com/olp/security/JwtAuthenticationFilter",
    "com/olp/service/PaymentService",
    "com/olp/service/PaymentWebhookService",
    "com/olp/service/RefundService",
    "com/olp/service/StudentExamLifecycleService",
    "com/olp/service/ExamService",
)
MIN_COVERAGE = 0.70


def main() -> int:
    if not JACOCO_XML.exists():
        print(f"JaCoCo XML not found at {JACOCO_XML}; run 'mvn test -B' first.")
        return 1

    tree = ET.parse(JACOCO_XML)
    root = tree.getroot()
    failures = []

    for cls in root.findall(".//class"):
        name = cls.attrib.get("name", "")
        if name not in CRITICAL_CLASSES:
            continue
        line_counter = next((c for c in cls.findall("counter") if c.attrib.get("type") == "LINE"), None)
        if line_counter is None:
            continue
        covered = int(line_counter.attrib["covered"])
        missed = int(line_counter.attrib["missed"])
        total = covered + missed
        ratio = (covered / total) if total else 1.0
        print(f"{name}: {ratio:.1%} ({covered}/{total})")
        if ratio < MIN_COVERAGE:
            failures.append((name, ratio))

    if failures:
        print("NFR-28 FAILED: classes below 70% coverage:", failures)
        return 1
    print("NFR-28 PASSED: all critical classes meet >= 70% line coverage.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
