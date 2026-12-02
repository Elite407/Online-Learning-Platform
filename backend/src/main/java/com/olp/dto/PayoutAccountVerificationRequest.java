package com.olp.dto;

/**
 * Step 63 / FR-I50 — Admin decision request for verifying or rejecting an instructor payout account (DR-PY07).
 */
public class PayoutAccountVerificationRequest {

    private boolean approved;
    private boolean identityChecked;
    private boolean nameVerified;
    private Integer expectedVersion;
    private String reason;

    public PayoutAccountVerificationRequest() {}

    public boolean isApproved() { return approved; }
    public void setApproved(boolean approved) { this.approved = approved; }

    public boolean isIdentityChecked() { return identityChecked; }
    public void setIdentityChecked(boolean identityChecked) { this.identityChecked = identityChecked; }

    public boolean isNameVerified() { return nameVerified; }
    public void setNameVerified(boolean nameVerified) { this.nameVerified = nameVerified; }

    public Integer getExpectedVersion() { return expectedVersion; }
    public void setExpectedVersion(Integer expectedVersion) { this.expectedVersion = expectedVersion; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
