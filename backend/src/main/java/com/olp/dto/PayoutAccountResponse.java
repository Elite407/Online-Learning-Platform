package com.olp.dto;

import java.time.LocalDateTime;

/**
 * Step 63 / FR-I50 — Masked payout account & tax identity response.
 * Never exposes raw account numbers, raw UPI IDs, raw PANs, or internal gateway tokens.
 */
public class PayoutAccountResponse {

    private boolean configured;
    private Integer accountId;
    private Integer instructorId;
    private String instructorName;
    private String accountType;
    private String accountHolderName;
    private boolean nameMatchVerified;
    private String maskedAccount;
    private boolean gatewayTokenized;
    private String bankName;
    private String ifscCode;
    private String upiProvider;
    private String maskedPan;
    private boolean panProvided;
    private String gstin;
    private String taxResidencyCountry;
    private String verificationStatus;
    private Integer verificationVersion;
    private boolean eligibleForPayout;
    private boolean reverificationRequired;
    private boolean consentGiven;
    private LocalDateTime consentGivenAt;
    private LocalDateTime verifiedAt;
    private String verifiedByName;
    private String rejectionReason;
    private String lastChangeReason;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String message;

    public PayoutAccountResponse() {}

    public boolean isConfigured() { return configured; }
    public void setConfigured(boolean configured) { this.configured = configured; }

    public Integer getAccountId() { return accountId; }
    public void setAccountId(Integer accountId) { this.accountId = accountId; }

    public Integer getInstructorId() { return instructorId; }
    public void setInstructorId(Integer instructorId) { this.instructorId = instructorId; }

    public String getInstructorName() { return instructorName; }
    public void setInstructorName(String instructorName) { this.instructorName = instructorName; }

    public String getAccountType() { return accountType; }
    public void setAccountType(String accountType) { this.accountType = accountType; }

    public String getAccountHolderName() { return accountHolderName; }
    public void setAccountHolderName(String accountHolderName) { this.accountHolderName = accountHolderName; }

    public boolean isNameMatchVerified() { return nameMatchVerified; }
    public void setNameMatchVerified(boolean nameMatchVerified) { this.nameMatchVerified = nameMatchVerified; }

    public String getMaskedAccount() { return maskedAccount; }
    public void setMaskedAccount(String maskedAccount) { this.maskedAccount = maskedAccount; }

    public boolean isGatewayTokenized() { return gatewayTokenized; }
    public void setGatewayTokenized(boolean gatewayTokenized) { this.gatewayTokenized = gatewayTokenized; }

    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }

    public String getIfscCode() { return ifscCode; }
    public void setIfscCode(String ifscCode) { this.ifscCode = ifscCode; }

    public String getUpiProvider() { return upiProvider; }
    public void setUpiProvider(String upiProvider) { this.upiProvider = upiProvider; }

    public String getMaskedPan() { return maskedPan; }
    public void setMaskedPan(String maskedPan) { this.maskedPan = maskedPan; }

    public boolean isPanProvided() { return panProvided; }
    public void setPanProvided(boolean panProvided) { this.panProvided = panProvided; }

    public String getGstin() { return gstin; }
    public void setGstin(String gstin) { this.gstin = gstin; }

    public String getTaxResidencyCountry() { return taxResidencyCountry; }
    public void setTaxResidencyCountry(String taxResidencyCountry) { this.taxResidencyCountry = taxResidencyCountry; }

    public String getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(String verificationStatus) { this.verificationStatus = verificationStatus; }

    public Integer getVerificationVersion() { return verificationVersion; }
    public void setVerificationVersion(Integer verificationVersion) { this.verificationVersion = verificationVersion; }

    public boolean isEligibleForPayout() { return eligibleForPayout; }
    public void setEligibleForPayout(boolean eligibleForPayout) { this.eligibleForPayout = eligibleForPayout; }

    public boolean isReverificationRequired() { return reverificationRequired; }
    public void setReverificationRequired(boolean reverificationRequired) { this.reverificationRequired = reverificationRequired; }

    public boolean isConsentGiven() { return consentGiven; }
    public void setConsentGiven(boolean consentGiven) { this.consentGiven = consentGiven; }

    public LocalDateTime getConsentGivenAt() { return consentGivenAt; }
    public void setConsentGivenAt(LocalDateTime consentGivenAt) { this.consentGivenAt = consentGivenAt; }

    public LocalDateTime getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(LocalDateTime verifiedAt) { this.verifiedAt = verifiedAt; }

    public String getVerifiedByName() { return verifiedByName; }
    public void setVerifiedByName(String verifiedByName) { this.verifiedByName = verifiedByName; }

    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }

    public String getLastChangeReason() { return lastChangeReason; }
    public void setLastChangeReason(String lastChangeReason) { this.lastChangeReason = lastChangeReason; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
