package com.olp.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Structured personal data portability export for self-service GDPR/DPDP requests (Issue #315, NFR-31).
 * Excludes password hashes, OTP tokens, and internal secrets.
 */
public class SelfServiceDataExportResponse {

    private Instant exportedAt;
    private Map<String, Object> profile;
    private List<Map<String, Object>> enrollments;
    private List<Map<String, Object>> payments;

    public Instant getExportedAt() { return exportedAt; }
    public void setExportedAt(Instant exportedAt) { this.exportedAt = exportedAt; }

    public Map<String, Object> getProfile() { return profile; }
    public void setProfile(Map<String, Object> profile) { this.profile = profile; }

    public List<Map<String, Object>> getEnrollments() { return enrollments; }
    public void setEnrollments(List<Map<String, Object>> enrollments) { this.enrollments = enrollments; }

    public List<Map<String, Object>> getPayments() { return payments; }
    public void setPayments(List<Map<String, Object>> payments) { this.payments = payments; }
}
