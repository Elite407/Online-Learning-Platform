package com.olp.dto;

import java.math.BigDecimal;

/**
 * Step 62 / FR-I49 — Summary counts and totals by canonical payout status.
 */
public class PayoutStatusSummaryDto {

    private long totalPayoutsCount;
    private long pendingCount;
    private BigDecimal pendingAmount;
    private long successfulCount;
    private BigDecimal successfulAmount;
    private long failedCount;
    private BigDecimal failedAmount;
    private long delayedCount;
    private BigDecimal delayedAmount;
    private long heldCount;
    private BigDecimal heldAmount;
    private long activeDisputesCount;
    private BigDecimal availableUnpaidBalance;

    public PayoutStatusSummaryDto() {
        this.pendingAmount = BigDecimal.ZERO;
        this.successfulAmount = BigDecimal.ZERO;
        this.failedAmount = BigDecimal.ZERO;
        this.delayedAmount = BigDecimal.ZERO;
        this.heldAmount = BigDecimal.ZERO;
        this.availableUnpaidBalance = BigDecimal.ZERO;
    }

    public long getTotalPayoutsCount() { return totalPayoutsCount; }
    public void setTotalPayoutsCount(long totalPayoutsCount) { this.totalPayoutsCount = totalPayoutsCount; }

    public long getPendingCount() { return pendingCount; }
    public void setPendingCount(long pendingCount) { this.pendingCount = pendingCount; }

    public BigDecimal getPendingAmount() { return pendingAmount; }
    public void setPendingAmount(BigDecimal pendingAmount) { this.pendingAmount = pendingAmount; }

    public long getSuccessfulCount() { return successfulCount; }
    public void setSuccessfulCount(long successfulCount) { this.successfulCount = successfulCount; }

    public BigDecimal getSuccessfulAmount() { return successfulAmount; }
    public void setSuccessfulAmount(BigDecimal successfulAmount) { this.successfulAmount = successfulAmount; }

    public long getFailedCount() { return failedCount; }
    public void setFailedCount(long failedCount) { this.failedCount = failedCount; }

    public BigDecimal getFailedAmount() { return failedAmount; }
    public void setFailedAmount(BigDecimal failedAmount) { this.failedAmount = failedAmount; }

    public long getDelayedCount() { return delayedCount; }
    public void setDelayedCount(long delayedCount) { this.delayedCount = delayedCount; }

    public BigDecimal getDelayedAmount() { return delayedAmount; }
    public void setDelayedAmount(BigDecimal delayedAmount) { this.delayedAmount = delayedAmount; }

    public long getHeldCount() { return heldCount; }
    public void setHeldCount(long heldCount) { this.heldCount = heldCount; }

    public BigDecimal getHeldAmount() { return heldAmount; }
    public void setHeldAmount(BigDecimal heldAmount) { this.heldAmount = heldAmount; }

    public long getActiveDisputesCount() { return activeDisputesCount; }
    public void setActiveDisputesCount(long activeDisputesCount) { this.activeDisputesCount = activeDisputesCount; }

    public BigDecimal getAvailableUnpaidBalance() { return availableUnpaidBalance; }
    public void setAvailableUnpaidBalance(BigDecimal availableUnpaidBalance) { this.availableUnpaidBalance = availableUnpaidBalance; }
}
