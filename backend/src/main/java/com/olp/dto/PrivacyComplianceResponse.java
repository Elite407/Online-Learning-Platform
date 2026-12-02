package com.olp.dto;

import java.time.LocalDateTime;

/**
 * ADM-034 (FR-A30): Response DTO for platform data-retention and privacy-compliance policy.
 */
public class PrivacyComplianceResponse {

    private int userAccountRetentionDays;
    private int deletedUserPurgeDays;
    private int examMonitoringLogRetentionDays;
    private int auditLogRetentionDays;
    private boolean requireExplicitConsent;
    private boolean autoAnonymizeOnDelete;
    private LocalDateTime updatedAt;

    public PrivacyComplianceResponse() {}

    public PrivacyComplianceResponse(int userAccountRetentionDays, int deletedUserPurgeDays,
                                     int examMonitoringLogRetentionDays, int auditLogRetentionDays,
                                     boolean requireExplicitConsent, boolean autoAnonymizeOnDelete,
                                     LocalDateTime updatedAt) {
        this.userAccountRetentionDays = userAccountRetentionDays;
        this.deletedUserPurgeDays = deletedUserPurgeDays;
        this.examMonitoringLogRetentionDays = examMonitoringLogRetentionDays;
        this.auditLogRetentionDays = auditLogRetentionDays;
        this.requireExplicitConsent = requireExplicitConsent;
        this.autoAnonymizeOnDelete = autoAnonymizeOnDelete;
        this.updatedAt = updatedAt;
    }

    public int getUserAccountRetentionDays() { return userAccountRetentionDays; }
    public void setUserAccountRetentionDays(int userAccountRetentionDays) { this.userAccountRetentionDays = userAccountRetentionDays; }

    public int getDeletedUserPurgeDays() { return deletedUserPurgeDays; }
    public void setDeletedUserPurgeDays(int deletedUserPurgeDays) { this.deletedUserPurgeDays = deletedUserPurgeDays; }

    public int getExamMonitoringLogRetentionDays() { return examMonitoringLogRetentionDays; }
    public void setExamMonitoringLogRetentionDays(int examMonitoringLogRetentionDays) { this.examMonitoringLogRetentionDays = examMonitoringLogRetentionDays; }

    public int getAuditLogRetentionDays() { return auditLogRetentionDays; }
    public void setAuditLogRetentionDays(int auditLogRetentionDays) { this.auditLogRetentionDays = auditLogRetentionDays; }

    public boolean isRequireExplicitConsent() { return requireExplicitConsent; }
    public void setRequireExplicitConsent(boolean requireExplicitConsent) { this.requireExplicitConsent = requireExplicitConsent; }

    public boolean isAutoAnonymizeOnDelete() { return autoAnonymizeOnDelete; }
    public void setAutoAnonymizeOnDelete(boolean autoAnonymizeOnDelete) { this.autoAnonymizeOnDelete = autoAnonymizeOnDelete; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
