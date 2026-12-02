package com.olp.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Step 63 / FR-I50 — Instructor Payout Account Details & Tax Identity Entity (DR-PY07).
 * Stores ONLY tokenized gateway references and masked bank/UPI/PAN details — never raw sensitive numbers.
 */
@Entity
@Table(name = "instructor_payout_accounts")
public class InstructorPayoutAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "instructor_id", nullable = false, unique = true)
    private User instructor;

    /**
     * 'BANK' or 'UPI'.
     */
    @Column(name = "account_type", nullable = false, length = 10)
    private String accountType;

    @Column(name = "account_holder_name", nullable = false, length = 150)
    private String accountHolderName;

    @Column(name = "name_match_verified", nullable = false)
    private Boolean nameMatchVerified = Boolean.FALSE;

    /**
     * Token returned by PaymentGateway — raw bank account number / UPI ID is never persisted.
     */
    @Column(name = "gateway_account_token", nullable = false, length = 120)
    private String gatewayAccountToken;

    /**
     * Masked display value (e.g., "•••• 6789" or "sh•••@okicici").
     */
    @Column(name = "masked_account", nullable = false, length = 60)
    private String maskedAccount;

    @Column(name = "bank_name", length = 120)
    private String bankName;

    @Column(name = "ifsc_code", length = 20)
    private String ifscCode;

    @Column(name = "upi_provider", length = 60)
    private String upiProvider;

    /**
     * Masked PAN (e.g., "AB•••••34F") — raw PAN is never persisted in plaintext.
     */
    @Column(name = "masked_pan", nullable = false, length = 20)
    private String maskedPan;

    /**
     * SHA-256 hash of normalized PAN for change detection and compliance checks.
     */
    @Column(name = "pan_hash", nullable = false, length = 64)
    private String panHash;

    @Column(name = "gstin", length = 20)
    private String gstin;

    @Column(name = "tax_residency_country", nullable = false, length = 10)
    private String taxResidencyCountry = "IN";

    /**
     * SHA-256 fingerprint of normalized payout & tax details used to force re-verification on any change.
     */
    @Column(name = "details_fingerprint", nullable = false, length = 64)
    private String detailsFingerprint;

    /**
     * 'PENDING', 'VERIFIED', 'REJECTED', or 'REVERIFICATION_REQUIRED'.
     */
    @Column(name = "verification_status", nullable = false, length = 30)
    private String verificationStatus = "PENDING";

    @Column(name = "verification_version", nullable = false)
    private Integer verificationVersion = 1;

    @Column(name = "consent_given", nullable = false)
    private Boolean consentGiven = Boolean.FALSE;

    @Column(name = "consent_given_at")
    private LocalDateTime consentGivenAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "verified_by")
    private User verifiedBy;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(name = "last_change_reason", columnDefinition = "TEXT")
    private String lastChangeReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
        if (this.taxResidencyCountry == null || this.taxResidencyCountry.isBlank()) {
            this.taxResidencyCountry = "IN";
        }
        if (this.verificationStatus == null || this.verificationStatus.isBlank()) {
            this.verificationStatus = "PENDING";
        }
        if (this.verificationVersion == null || this.verificationVersion < 1) {
            this.verificationVersion = 1;
        }
        if (this.nameMatchVerified == null) {
            this.nameMatchVerified = Boolean.FALSE;
        }
        if (this.consentGiven == null) {
            this.consentGiven = Boolean.FALSE;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public InstructorPayoutAccount() {}

    public boolean isVerifiedForPayout() {
        return "VERIFIED".equalsIgnoreCase(this.verificationStatus)
                && Boolean.TRUE.equals(this.nameMatchVerified)
                && Boolean.TRUE.equals(this.consentGiven)
                && this.maskedPan != null && !this.maskedPan.isBlank();
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public User getInstructor() { return instructor; }
    public void setInstructor(User instructor) { this.instructor = instructor; }

    public String getAccountType() { return accountType; }
    public void setAccountType(String accountType) { this.accountType = accountType; }

    public String getAccountHolderName() { return accountHolderName; }
    public void setAccountHolderName(String accountHolderName) { this.accountHolderName = accountHolderName; }

    public Boolean getNameMatchVerified() { return nameMatchVerified; }
    public void setNameMatchVerified(Boolean nameMatchVerified) { this.nameMatchVerified = nameMatchVerified; }

    public String getGatewayAccountToken() { return gatewayAccountToken; }
    public void setGatewayAccountToken(String gatewayAccountToken) { this.gatewayAccountToken = gatewayAccountToken; }

    public String getMaskedAccount() { return maskedAccount; }
    public void setMaskedAccount(String maskedAccount) { this.maskedAccount = maskedAccount; }

    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }

    public String getIfscCode() { return ifscCode; }
    public void setIfscCode(String ifscCode) { this.ifscCode = ifscCode; }

    public String getUpiProvider() { return upiProvider; }
    public void setUpiProvider(String upiProvider) { this.upiProvider = upiProvider; }

    public String getMaskedPan() { return maskedPan; }
    public void setMaskedPan(String maskedPan) { this.maskedPan = maskedPan; }

    public String getPanHash() { return panHash; }
    public void setPanHash(String panHash) { this.panHash = panHash; }

    public String getGstin() { return gstin; }
    public void setGstin(String gstin) { this.gstin = gstin; }

    public String getTaxResidencyCountry() { return taxResidencyCountry; }
    public void setTaxResidencyCountry(String taxResidencyCountry) { this.taxResidencyCountry = taxResidencyCountry; }

    public String getDetailsFingerprint() { return detailsFingerprint; }
    public void setDetailsFingerprint(String detailsFingerprint) { this.detailsFingerprint = detailsFingerprint; }

    public String getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(String verificationStatus) { this.verificationStatus = verificationStatus; }

    public Integer getVerificationVersion() { return verificationVersion; }
    public void setVerificationVersion(Integer verificationVersion) { this.verificationVersion = verificationVersion; }

    public Boolean getConsentGiven() { return consentGiven; }
    public void setConsentGiven(Boolean consentGiven) { this.consentGiven = consentGiven; }

    public LocalDateTime getConsentGivenAt() { return consentGivenAt; }
    public void setConsentGivenAt(LocalDateTime consentGivenAt) { this.consentGivenAt = consentGivenAt; }

    public User getVerifiedBy() { return verifiedBy; }
    public void setVerifiedBy(User verifiedBy) { this.verifiedBy = verifiedBy; }

    public LocalDateTime getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(LocalDateTime verifiedAt) { this.verifiedAt = verifiedAt; }

    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }

    public String getLastChangeReason() { return lastChangeReason; }
    public void setLastChangeReason(String lastChangeReason) { this.lastChangeReason = lastChangeReason; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
