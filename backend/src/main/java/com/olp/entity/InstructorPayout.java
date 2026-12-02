package com.olp.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Step 62 / FR-I49 — Instructor Payout History & Lifecycle Entity.
 * Tracks payout transfers, gateway references, webhook-driven status updates (FR-PG08, FR-PG14),
 * and active dispute hold states (DR-PY09).
 */
@Entity
@Table(name = "instructor_payouts")
public class InstructorPayout {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "instructor_id", nullable = false)
    private User instructor;

    @Column(name = "gateway_reference", nullable = false, unique = true, length = 120)
    private String gatewayReference;

    @Column(name = "amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "gross_royalty", nullable = false, precision = 10, scale = 2)
    private BigDecimal grossRoyalty = BigDecimal.ZERO;

    @Column(name = "withholding_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal withholdingAmount = BigDecimal.ZERO;

    @Column(name = "refund_debt_recovered", nullable = false, precision = 10, scale = 2)
    private BigDecimal refundDebtRecovered = BigDecimal.ZERO;

    @Column(name = "currency", nullable = false, length = 10)
    private String currency = "INR";

    /**
     * Canonical FR-I49 status: 'pending', 'successful', 'failed', 'delayed', or 'held'.
     */
    @Column(name = "status", nullable = false, length = 20)
    private String status = "pending";

    /**
     * Stores the status prior to entering a DR-PY09 dispute/admin hold so resolution restores accurately.
     */
    @Column(name = "pre_hold_status", length = 20)
    private String preHoldStatus;

    @Column(name = "dispute_active", nullable = false)
    private Boolean disputeActive = Boolean.FALSE;

    @Column(name = "dispute_reason", columnDefinition = "TEXT")
    private String disputeReason;

    @Column(name = "status_reason", columnDefinition = "TEXT")
    private String statusReason;

    @Column(name = "bank_name", length = 120)
    private String bankName;

    @Column(name = "ifsc_code", length = 32)
    private String ifscCode;

    @Column(name = "masked_account", length = 40)
    private String maskedAccount;

    /**
     * Comma-separated instructor_earnings.id values covered by this payout.
     */
    @Column(name = "earning_ids", columnDefinition = "TEXT")
    private String earningIds;

    @Column(name = "last_webhook_event_id", length = 100)
    private String lastWebhookEventId;

    @Column(name = "payout_date", nullable = false)
    private LocalDateTime payoutDate;

    @Column(name = "settled_at")
    private LocalDateTime settledAt;

    @Column(name = "held_at")
    private LocalDateTime heldAt;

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
        if (this.payoutDate == null) {
            this.payoutDate = now;
        }
        if (this.currency == null || this.currency.isBlank()) {
            this.currency = "INR";
        }
        if (this.status == null || this.status.isBlank()) {
            this.status = "pending";
        }
        if (this.disputeActive == null) {
            this.disputeActive = Boolean.FALSE;
        }
        if (this.amount == null) {
            this.amount = BigDecimal.ZERO;
        }
        if (this.grossRoyalty == null) {
            this.grossRoyalty = BigDecimal.ZERO;
        }
        if (this.withholdingAmount == null) {
            this.withholdingAmount = BigDecimal.ZERO;
        }
        if (this.refundDebtRecovered == null) {
            this.refundDebtRecovered = BigDecimal.ZERO;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public InstructorPayout() {}

    public List<Integer> getEarningIdList() {
        if (this.earningIds == null || this.earningIds.isBlank()) {
            return new ArrayList<>();
        }
        return Arrays.stream(this.earningIds.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> {
                    try {
                        return Integer.valueOf(s);
                    } catch (NumberFormatException ex) {
                        return null;
                    }
                })
                .filter(java.util.Objects::nonNull)
                .distinct()
                .collect(Collectors.toCollection(ArrayList::new));
    }

    public void setEarningIdList(List<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            this.earningIds = null;
            return;
        }
        this.earningIds = ids.stream()
                .filter(java.util.Objects::nonNull)
                .distinct()
                .sorted()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
    }

    public String getEffectiveStatus() {
        if (Boolean.TRUE.equals(this.disputeActive)) {
            return "held";
        }
        return this.status == null ? "pending" : this.status;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public User getInstructor() { return instructor; }
    public void setInstructor(User instructor) { this.instructor = instructor; }

    public String getGatewayReference() { return gatewayReference; }
    public void setGatewayReference(String gatewayReference) { this.gatewayReference = gatewayReference; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public BigDecimal getGrossRoyalty() { return grossRoyalty; }
    public void setGrossRoyalty(BigDecimal grossRoyalty) { this.grossRoyalty = grossRoyalty; }

    public BigDecimal getWithholdingAmount() { return withholdingAmount; }
    public void setWithholdingAmount(BigDecimal withholdingAmount) { this.withholdingAmount = withholdingAmount; }

    public BigDecimal getRefundDebtRecovered() { return refundDebtRecovered; }
    public void setRefundDebtRecovered(BigDecimal refundDebtRecovered) { this.refundDebtRecovered = refundDebtRecovered; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getPreHoldStatus() { return preHoldStatus; }
    public void setPreHoldStatus(String preHoldStatus) { this.preHoldStatus = preHoldStatus; }

    public Boolean getDisputeActive() { return disputeActive; }
    public void setDisputeActive(Boolean disputeActive) { this.disputeActive = disputeActive; }

    public String getDisputeReason() { return disputeReason; }
    public void setDisputeReason(String disputeReason) { this.disputeReason = disputeReason; }

    public String getStatusReason() { return statusReason; }
    public void setStatusReason(String statusReason) { this.statusReason = statusReason; }

    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }

    public String getIfscCode() { return ifscCode; }
    public void setIfscCode(String ifscCode) { this.ifscCode = ifscCode; }

    public String getMaskedAccount() { return maskedAccount; }
    public void setMaskedAccount(String maskedAccount) { this.maskedAccount = maskedAccount; }

    public String getEarningIds() { return earningIds; }
    public void setEarningIds(String earningIds) { this.earningIds = earningIds; }

    public String getLastWebhookEventId() { return lastWebhookEventId; }
    public void setLastWebhookEventId(String lastWebhookEventId) { this.lastWebhookEventId = lastWebhookEventId; }

    public LocalDateTime getPayoutDate() { return payoutDate; }
    public void setPayoutDate(LocalDateTime payoutDate) { this.payoutDate = payoutDate; }

    public LocalDateTime getSettledAt() { return settledAt; }
    public void setSettledAt(LocalDateTime settledAt) { this.settledAt = settledAt; }

    public LocalDateTime getHeldAt() { return heldAt; }
    public void setHeldAt(LocalDateTime heldAt) { this.heldAt = heldAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
