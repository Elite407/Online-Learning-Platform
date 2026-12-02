package com.olp.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Step 62 / FR-I49 — Single payout history record for the instructor payout dashboard.
 * Surfaces canonical statuses: pending, successful, failed, delayed, and held (DR-PY09).
 */
public class PayoutHistoryItemDto {

    private Integer payoutId;
    private Integer instructorId;
    private String instructorName;
    private LocalDateTime payoutDate;
    private LocalDateTime settledAt;
    private LocalDateTime updatedAt;
    private BigDecimal amount;
    private BigDecimal grossRoyalty;
    private BigDecimal withholdingAmount;
    private BigDecimal refundDebtRecovered;
    private String currency;
    private String status;
    private String underlyingStatus;
    private boolean disputeActive;
    private String holdReason;
    private String statusReason;
    private String gatewayReference;
    private String lastWebhookEventId;
    private String bankName;
    private String ifscCode;
    private String maskedAccount;
    private List<Integer> earningIds;
    private List<String> courseTitles;
    private String source;

    public PayoutHistoryItemDto() {}

    public Integer getPayoutId() { return payoutId; }
    public void setPayoutId(Integer payoutId) { this.payoutId = payoutId; }

    public Integer getInstructorId() { return instructorId; }
    public void setInstructorId(Integer instructorId) { this.instructorId = instructorId; }

    public String getInstructorName() { return instructorName; }
    public void setInstructorName(String instructorName) { this.instructorName = instructorName; }

    public LocalDateTime getPayoutDate() { return payoutDate; }
    public void setPayoutDate(LocalDateTime payoutDate) { this.payoutDate = payoutDate; }

    public LocalDateTime getSettledAt() { return settledAt; }
    public void setSettledAt(LocalDateTime settledAt) { this.settledAt = settledAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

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

    public String getUnderlyingStatus() { return underlyingStatus; }
    public void setUnderlyingStatus(String underlyingStatus) { this.underlyingStatus = underlyingStatus; }

    public boolean isDisputeActive() { return disputeActive; }
    public void setDisputeActive(boolean disputeActive) { this.disputeActive = disputeActive; }

    public String getHoldReason() { return holdReason; }
    public void setHoldReason(String holdReason) { this.holdReason = holdReason; }

    public String getStatusReason() { return statusReason; }
    public void setStatusReason(String statusReason) { this.statusReason = statusReason; }

    public String getGatewayReference() { return gatewayReference; }
    public void setGatewayReference(String gatewayReference) { this.gatewayReference = gatewayReference; }

    public String getLastWebhookEventId() { return lastWebhookEventId; }
    public void setLastWebhookEventId(String lastWebhookEventId) { this.lastWebhookEventId = lastWebhookEventId; }

    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }

    public String getIfscCode() { return ifscCode; }
    public void setIfscCode(String ifscCode) { this.ifscCode = ifscCode; }

    public String getMaskedAccount() { return maskedAccount; }
    public void setMaskedAccount(String maskedAccount) { this.maskedAccount = maskedAccount; }

    public List<Integer> getEarningIds() { return earningIds; }
    public void setEarningIds(List<Integer> earningIds) { this.earningIds = earningIds; }

    public List<String> getCourseTitles() { return courseTitles; }
    public void setCourseTitles(List<String> courseTitles) { this.courseTitles = courseTitles; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
}
