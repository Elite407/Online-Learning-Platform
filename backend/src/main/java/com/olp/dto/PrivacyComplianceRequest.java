package com.olp.dto;

/**
 * ADM-034 (FR-A30): Request payload to update data-retention and privacy-compliance settings.
 */
public class PrivacyComplianceRequest {

    private Integer userAccountRetentionDays;
    private Integer deletedUserPurgeDays;
    private Integer examMonitoringLogRetentionDays;
    private Integer auditLogRetentionDays;
    private Boolean requireExplicitConsent;
    private Boolean autoAnonymizeOnDelete;

    public PrivacyComplianceRequest() {}

    public Integer getUserAccountRetentionDays() { return userAccountRetentionDays; }
    public void setUserAccountRetentionDays(Integer userAccountRetentionDays) { this.userAccountRetentionDays = userAccountRetentionDays; }

    public Integer getDeletedUserPurgeDays() { return deletedUserPurgeDays; }
    public void setDeletedUserPurgeDays(Integer deletedUserPurgeDays) { this.deletedUserPurgeDays = deletedUserPurgeDays; }

    public Integer getExamMonitoringLogRetentionDays() { return examMonitoringLogRetentionDays; }
    public void setExamMonitoringLogRetentionDays(Integer examMonitoringLogRetentionDays) { this.examMonitoringLogRetentionDays = examMonitoringLogRetentionDays; }

    public Integer getAuditLogRetentionDays() { return auditLogRetentionDays; }
    public void setAuditLogRetentionDays(Integer auditLogRetentionDays) { this.auditLogRetentionDays = auditLogRetentionDays; }

    public Boolean getRequireExplicitConsent() { return requireExplicitConsent; }
    public void setRequireExplicitConsent(Boolean requireExplicitConsent) { this.requireExplicitConsent = requireExplicitConsent; }

    public Boolean getAutoAnonymizeOnDelete() { return autoAnonymizeOnDelete; }
    public void setAutoAnonymizeOnDelete(Boolean autoAnonymizeOnDelete) { this.autoAnonymizeOnDelete = autoAnonymizeOnDelete; }
}
