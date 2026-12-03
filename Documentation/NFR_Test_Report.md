# Non-Functional Requirements (NFR) Local Test Report

**Project:** Online Learning Platform (OLP)  
**Branch:** `NFR-testing`  
**Reference Specification:** `Documentation/Requirements/Non_Functional_Requirements.md`  
**Date:** 2026-12-03  

---

## 1. Executive Summary

This report documents the Non-Functional Requirements (NFR) verification tests executed locally against the Online Learning Platform codebase. All locally executable backend Java NFR tests, full backend regression tests, and Python infrastructure/compliance NFR checks passed with zero failures and zero errors.

| Test Suite | Command Executed | Tests Run | Passed | Failed | Errors | Skipped | Status |
|---|---|---:|---:|---:|---:|---:|---|
| Backend Java NFR Suite | `mvn -f backend/pom.xml test -B -Dtest=NfrPerformanceAndStreamingTest,NfrSecurityAndComplianceTest,NfrExamResilienceAndPrivacyTest,NfrRemainingBackendTest -DforkCount=0` | 13 | 13 | 0 | 0 | 0 | PASS |
| Full Backend Suite (incl. NFR) | `mvn -f backend/pom.xml clean test -B -DforkCount=0` | 2,112 | 2,112 | 0 | 0 | 0 | PASS |
| Python Ops & Compliance NFR Suite | `python -m unittest discover -s ops/nfr -p "test_*.py" -v` | 5 | 5 | 0 | 0 | 0 | PASS |
| AI Service Latency NFR (`NFR-04`) | `python -m unittest test_nfr_performance.py -v` (in `ai-service/`) | 1 | 1 | 0 | 0 | 0 | PASS |

---

## 2. Detailed NFR Test Coverage (Locally Executed)

### 2.1 Backend Java NFR Suite

1. **`NfrPerformanceAndStreamingTest`** (`backend/src/test/java/com/olp/nfr/NfrPerformanceAndStreamingTest.java`)
   - **NFR-01 & NFR-26** (`nfr01AndNfr26_hlsMasterPlaylistContainsAdaptiveBitrateVariantsWithinLatencyTarget`): Verified `MediaStreamController.streamHls` returns `200 OK`, `application/vnd.apple.mpegurl`, `#EXTM3U` master playlist containing multiple bitrate variants (`BANDWIDTH=2500000`, `BANDWIDTH=800000`), within the `< 3000 ms` threshold.
   - **NFR-06** (`nfr06_concurrentHlsStreamRequestsSucceedWithoutErrors`): Executed 32 concurrent threads requesting HLS manifests via `ExecutorService`; all 32 requests returned `200 OK` without errors.
   - **NFR-02** (`nfr02_catalogPaginatedSearchRespondsWithinTwoSeconds`): Verified `CourseCatalogService.getPublishedCourses` with SQL-paginated `PageImpl` (10,000 total elements) completes within `< 2000 ms`.

2. **`NfrSecurityAndComplianceTest`** (`backend/src/test/java/com/olp/nfr/NfrSecurityAndComplianceTest.java`)
   - **NFR-13** (`nfr13_passwordHashingUsesBcryptAndNeverStoresPlaintext`): Verified `BCryptPasswordEncoder` produces `$2a$`/`$2b$`/`$2y$` hashes, matches valid passwords, and rejects invalid passwords.
   - **NFR-15** (`nfr15_entitiesAndDtosNeverPersistRawCardNumbersOrCvv`): Scanned all classes in `com.olp.entity` and `com.olp.dto` via reflection; confirmed no fields exist for `cardnumber`, `cvv`, `cvc`, or `trackdata`.
   - **NFR-19** (`nfr19_adminAuditControllerExposesReadOnlyEndpoints`): Verified `AdminAuditController` exposes no `POST`, `PUT`, `PATCH`, or `DELETE` mappings.
   - **NFR-23** (`nfr23_globalExceptionHandlerReturnsSanitizedErrorResponses`): Verified `GlobalExceptionHandler` returns sanitized `ErrorResponse` payloads for 400, 403, and 404 responses without exposing stack traces or internal exception class names.
   - **NFR-27 & NFR-29** (`nfr27AndNfr29_thirdPartyIntegrationsAbstractedBehindInterfaces`): Verified `PaymentService` depends on the `PaymentGateway` interface and `MediaStreamController` depends on the `ObjectStorageService` interface.

3. **`NfrExamResilienceAndPrivacyTest`** (`backend/src/test/java/com/olp/nfr/NfrExamResilienceAndPrivacyTest.java`)
   - **NFR-03 & NFR-11** (`nfr03AndNfr11_examAutosavePersistsUnderOneSecondAndResumesAfterDisconnect`): Verified `StudentExamLifecycleService.save` persists an exam answer within `< 1000 ms` and `attempt()` resumes `IN_PROGRESS` state after simulated disconnect.
   - **NFR-11** (`nfr11_expiredAttemptRejectsLateSave`): Verified a submitted/expired attempt rejects late answer saves with `409 CONFLICT`.
   - **NFR-18 & NFR-32** (`nfr18AndNfr32_screenShareConsentAndMonitoringLogsEnforceOwnershipAndRbac`): Verified `ExamActivityLogService.recordScreenShareConsent` records consent, rejects cross-student tampering with `AccessDeniedException`, and `getAttemptLogs` enforces owner/assigned-instructor/admin RBAC.

4. **`NfrRemainingBackendTest`** (`backend/src/test/java/com/olp/nfr/NfrRemainingBackendTest.java`)
   - **NFR-16** (`nfr16_webhookControllerRejectsInvalidOrMissingSignature`): Verified `PaymentWebhookController.handleWebhook` rejects invalid or missing HMAC signatures with `400 BAD_REQUEST` and error status.
   - **NFR-30 & NFR-31** (`nfr30AndNfr31_adminComplianceExportReturnsSubjectDataAndAudits`): Verified `AdminPlatformConfigService.exportUserData` returns complete subject data and executes within `< 4000 ms`.

5. **Admin RBAC (`NFR-17`, included in Full Backend Suite)**
   - Verified in `AdminAuthVerificationTest` (14 tests) and `AdminFeaturesSecurityTest` (2 tests): student, instructor, and unauthenticated requests are denied (`403`/`401`) across `/api/admin/**`, while `admin` and permission-scoped `sub_admin` accounts are enforced.

### 2.2 Python Ops & Compliance NFR Suite

**`TestInfraAndComplianceNfr`** (`ops/nfr/test_infra_and_compliance_nfr.py`)
- **NFR-08 & NFR-34** (`test_nfr08_and_nfr34_k8s_deployment_ha_and_daily_backup_cron`): Verified `ops/payments/deployment.example.yaml` defines `replicas: 2`, `maxUnavailable: 0`, readiness/liveness probes, and a daily `0 0 * * *` backup CronJob.
- **NFR-14** (`test_nfr14_nginx_tls_enforces_tls12_plus_and_https_redirect`): Verified `ops/payments/nginx-tls.example.conf` restricts protocols to `TLSv1.2 TLSv1.3`, excludes `SSLv3`/`TLSv1.0`/`TLSv1.1`, enforces `308` HTTPS redirect, and sets `Strict-Transport-Security`.
- **NFR-19 & NFR-33** (`test_nfr19_and_nfr33_financial_audit_immutability_triggers_present`): Verified `db/migrations/20261110-payment-hardening.sql` defines `BEFORE UPDATE OR DELETE OR TRUNCATE` triggers on `financial_ledger` and `webhook_events`.
- **NFR-34 & NFR-35** (`test_nfr34_and_nfr35_backup_script_supports_encrypted_backup_verify_and_prune`): Verified `ops/payments/finance_backup.py` implements `backup`, `verify`, `prune`, `--retention-days`, and `-aes-256-cbc` encryption.

**`TestAvailabilitySlaNfr`** (`ops/nfr/test_availability_sla.py`)
- **NFR-09** (`test_nfr09_monthly_uptime_99_5_percent_passes`): Verified `ops/payments/availability_probe.py` computes `observedAvailabilityPercent >= 99.5` accurately on 1,000-sample monthly logs.

### 2.3 AI Service Latency NFR Suite (`NFR-04`)

**`TestAiNfrPerformance`** (`ai-service/test_nfr_performance.py`)
- **NFR-04** (`test_nfr04_health_and_synthesize_respond_under_five_seconds`): Verified Flask `/health` and `/synthesize` endpoints respond with `200 OK` well under the `5.0 s` threshold (`0.321 s`).

---

## 3. Proof of Work (Screenshots)

### 3.1 Backend Java NFR Test Suite (13/13 Passed)

![Backend Java NFR Test Suite Output](nfr-screenshots/01-java-nfr-tests.png)

### 3.2 Full Backend Regression Suite (2,112/2,112 Passed)

![Full Backend Regression Suite Output](nfr-screenshots/02-full-backend-suite.png)

### 3.3 Python Ops & Compliance NFR Suite (5/5 Passed)

![Python Ops and Compliance NFR Suite Output](nfr-screenshots/03-python-ops-nfr-tests.png)

---

## 4. Post-Deployment NFR Verification Runbook

The following checks require external tools or live deployed services (with valid PostgreSQL credentials configured in `application.properties` or environment variables):

1. **Load & Scalability (`NFR-01`, `NFR-02`, `NFR-06`, `NFR-07`)**:
   - Script: `ops/nfr/k6/nfr_load_suite.js`
   - Command: `k6 run -e BASE_URL=http://localhost:8080 -e STUDENT_JWT=<JWT> ops/nfr/k6/nfr_load_suite.js`
2. **Browser, Responsive & WCAG 2.1 AA (`NFR-20`, `NFR-21`, `NFR-24`, `NFR-25`)**:
   - Spec: `frontend/focotech-react/tests/nfr/nfr_ui_checks.spec.js`
   - Commands: `npx --prefix frontend/focotech-react playwright install` followed by `npx --prefix frontend/focotech-react playwright test frontend/focotech-react/tests/nfr/nfr_ui_checks.spec.js`
3. **Critical Module Coverage Gate (`NFR-28`)**:
   - Script: `ops/nfr/check_critical_coverage.py`
   - Commands: `mvn -f backend/pom.xml test -B` (forked JVM mode) followed by `python ops/nfr/check_critical_coverage.py`
4. **Monthly Availability & Encrypted Backup/RTO (`NFR-09`, `NFR-10`, `NFR-34`, `NFR-35`)**:
   - Scripts: `ops/payments/availability_probe.py` and `ops/payments/finance_backup.py`
