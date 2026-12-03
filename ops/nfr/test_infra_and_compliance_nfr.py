"""NFR-08, NFR-14, NFR-19, NFR-33, NFR-34, NFR-35 infrastructure & compliance checks."""

import pathlib
import re
import unittest

REPO_ROOT = pathlib.Path(__file__).resolve().parents[2]


class TestInfraAndComplianceNfr(unittest.TestCase):

    def test_nfr08_and_nfr34_k8s_deployment_ha_and_daily_backup_cron(self):
        manifest = (REPO_ROOT / "ops" / "payments" / "deployment.example.yaml").read_text(encoding="utf-8")
        self.assertIn("replicas: 2", manifest)
        self.assertIn("maxUnavailable: 0", manifest)
        self.assertIn("/actuator/health/readiness", manifest)
        self.assertIn("/actuator/health/liveness", manifest)
        self.assertIn('schedule: "0 0 * * *"', manifest)

    def test_nfr14_nginx_tls_enforces_tls12_plus_and_https_redirect(self):
        nginx_conf = (REPO_ROOT / "ops" / "payments" / "nginx-tls.example.conf").read_text(encoding="utf-8")
        self.assertIn("ssl_protocols TLSv1.2 TLSv1.3;", nginx_conf)
        self.assertNotRegex(nginx_conf, r"\b(SSLv3|TLSv1\.0|TLSv1\.1)\b")
        self.assertIn("return 308 https://$host$request_uri;", nginx_conf)
        self.assertIn("Strict-Transport-Security", nginx_conf)

    def test_nfr19_and_nfr33_financial_audit_immutability_triggers_present(self):
        sql = (REPO_ROOT / "db" / "migrations" / "20261110-payment-hardening.sql").read_text(encoding="utf-8")
        self.assertRegex(sql, r"CREATE TRIGGER\s+protect_financial_ledger\s+BEFORE UPDATE OR DELETE OR TRUNCATE")
        self.assertRegex(sql, r"CREATE TRIGGER\s+protect_webhook_history\s+BEFORE UPDATE OR DELETE OR TRUNCATE")

    def test_nfr34_and_nfr35_backup_script_supports_encrypted_backup_verify_and_prune(self):
        backup_py = (REPO_ROOT / "ops" / "payments" / "finance_backup.py").read_text(encoding="utf-8")
        for keyword in ("backup", "verify", "prune", "--retention-days", "-aes-256-cbc"):
            self.assertIn(keyword, backup_py)


if __name__ == "__main__":
    unittest.main()
