package com.olp.dto;

import java.math.BigDecimal;

/**
 * Step 64 / FR-I72 — Request to issue a corrected version (vN+1) of an immutable payout statement (DR-PY06).
 */
public class PayoutStatementCorrectionRequest {

    private String correctionReason;
    private BigDecimal adjustmentAmount; // Optional admin-only monetary adjustment

    public PayoutStatementCorrectionRequest() {}

    public String getCorrectionReason() { return correctionReason; }
    public void setCorrectionReason(String correctionReason) { this.correctionReason = correctionReason; }

    public BigDecimal getAdjustmentAmount() { return adjustmentAmount; }
    public void setAdjustmentAmount(BigDecimal adjustmentAmount) { this.adjustmentAmount = adjustmentAmount; }
}
