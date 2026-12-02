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
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Step 64 / FR-I72 — Immutable Instructor Payout & TDS Statement Entity (DR-PY06, FR-A25).
 * Issued financial figures and tax rate snapshots are immutable; corrections create a new version
 * linking back to the superseded statement via supersedesStatementId.
 */
@Entity
@Table(name = "instructor_payout_statements")
public class InstructorPayoutStatement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "statement_number", nullable = false, unique = true, length = 80, updatable = false)
    private String statementNumber;

    @Column(name = "statement_series_key", nullable = false, length = 64, updatable = false)
    private String statementSeriesKey;

    @Column(name = "version_number", nullable = false, updatable = false)
    private Integer versionNumber = 1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "instructor_id", nullable = false, updatable = false)
    private User instructor;

    @Column(name = "period_type", nullable = false, length = 20, updatable = false)
    private String periodType = "MONTHLY";

    @Column(name = "period_label", nullable = false, length = 60, updatable = false)
    private String periodLabel;

    @Column(name = "period_start", nullable = false, updatable = false)
    private LocalDateTime periodStart;

    @Column(name = "period_end", nullable = false, updatable = false)
    private LocalDateTime periodEnd;

    @Column(name = "currency", nullable = false, length = 10, updatable = false)
    private String currency = "INR";

    @Column(name = "gross_sales", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal grossSales = BigDecimal.ZERO;

    @Column(name = "refunds_amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal refundsAmount = BigDecimal.ZERO;

    @Column(name = "net_sales", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal netSales = BigDecimal.ZERO;

    @Column(name = "commission_rate", nullable = false, precision = 6, scale = 4, updatable = false)
    private BigDecimal commissionRate = BigDecimal.ZERO;

    @Column(name = "base_commission", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal baseCommission = BigDecimal.ZERO;

    @Column(name = "commission_gst_rate", nullable = false, precision = 6, scale = 4, updatable = false)
    private BigDecimal commissionGstRate = BigDecimal.ZERO;

    @Column(name = "commission_gst_amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal commissionGstAmount = BigDecimal.ZERO;

    @Column(name = "total_commission", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal totalCommission = BigDecimal.ZERO;

    @Column(name = "gross_royalty", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal grossRoyalty = BigDecimal.ZERO;

    @Column(name = "tds_rate", nullable = false, precision = 6, scale = 4, updatable = false)
    private BigDecimal tdsRate = BigDecimal.ZERO;

    @Column(name = "tds_amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal tdsAmount = BigDecimal.ZERO;

    @Column(name = "adjustment_amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal adjustmentAmount = BigDecimal.ZERO;

    @Column(name = "net_payable_amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal netPayableAmount = BigDecimal.ZERO;

    @Column(name = "confirmed_transactions_count", nullable = false, updatable = false)
    private Integer confirmedTransactionsCount = 0;

    @Column(name = "payouts_count", nullable = false, updatable = false)
    private Integer payoutsCount = 0;

    @Column(name = "paid_out_in_period", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal paidOutInPeriod = BigDecimal.ZERO;

    @Column(name = "masked_pan", length = 20, updatable = false)
    private String maskedPan;

    @Column(name = "masked_payout_account", length = 60, updatable = false)
    private String maskedPayoutAccount;

    @Column(name = "line_items_json", columnDefinition = "TEXT", updatable = false)
    private String lineItemsJson;

    /**
     * 'ISSUED' (active immutable statement) or 'SUPERSEDED' (replaced by a newer correction version).
     */
    @Column(name = "status", nullable = false, length = 20)
    private String status = "ISSUED";

    @Column(name = "is_latest", nullable = false)
    private Boolean isLatest = Boolean.TRUE;

    @Column(name = "supersedes_statement_id", updatable = false)
    private Integer supersedesStatementId;

    @Column(name = "correction_reason", columnDefinition = "TEXT", updatable = false)
    private String correctionReason;

    @Column(name = "sha256_digest", nullable = false, length = 64, updatable = false)
    private String sha256Digest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "issued_by", nullable = false, updatable = false)
    private User issuedBy;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private LocalDateTime issuedAt;

    @PrePersist
    protected void onCreate() {
        if (this.issuedAt == null) {
            this.issuedAt = LocalDateTime.now();
        }
        if (this.currency == null || this.currency.isBlank()) {
            this.currency = "INR";
        }
        if (this.status == null || this.status.isBlank()) {
            this.status = "ISSUED";
        }
        if (this.isLatest == null) {
            this.isLatest = Boolean.TRUE;
        }
        if (this.versionNumber == null || this.versionNumber < 1) {
            this.versionNumber = 1;
        }
    }

    public InstructorPayoutStatement() {}

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public String getStatementNumber() { return statementNumber; }
    public void setStatementNumber(String statementNumber) { this.statementNumber = statementNumber; }

    public String getStatementSeriesKey() { return statementSeriesKey; }
    public void setStatementSeriesKey(String statementSeriesKey) { this.statementSeriesKey = statementSeriesKey; }

    public Integer getVersionNumber() { return versionNumber; }
    public void setVersionNumber(Integer versionNumber) { this.versionNumber = versionNumber; }

    public User getInstructor() { return instructor; }
    public void setInstructor(User instructor) { this.instructor = instructor; }

    public String getPeriodType() { return periodType; }
    public void setPeriodType(String periodType) { this.periodType = periodType; }

    public String getPeriodLabel() { return periodLabel; }
    public void setPeriodLabel(String periodLabel) { this.periodLabel = periodLabel; }

    public LocalDateTime getPeriodStart() { return periodStart; }
    public void setPeriodStart(LocalDateTime periodStart) { this.periodStart = periodStart; }

    public LocalDateTime getPeriodEnd() { return periodEnd; }
    public void setPeriodEnd(LocalDateTime periodEnd) { this.periodEnd = periodEnd; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public BigDecimal getGrossSales() { return grossSales; }
    public void setGrossSales(BigDecimal grossSales) { this.grossSales = grossSales; }

    public BigDecimal getRefundsAmount() { return refundsAmount; }
    public void setRefundsAmount(BigDecimal refundsAmount) { this.refundsAmount = refundsAmount; }

    public BigDecimal getNetSales() { return netSales; }
    public void setNetSales(BigDecimal netSales) { this.netSales = netSales; }

    public BigDecimal getCommissionRate() { return commissionRate; }
    public void setCommissionRate(BigDecimal commissionRate) { this.commissionRate = commissionRate; }

    public BigDecimal getBaseCommission() { return baseCommission; }
    public void setBaseCommission(BigDecimal baseCommission) { this.baseCommission = baseCommission; }

    public BigDecimal getCommissionGstRate() { return commissionGstRate; }
    public void setCommissionGstRate(BigDecimal commissionGstRate) { this.commissionGstRate = commissionGstRate; }

    public BigDecimal getCommissionGstAmount() { return commissionGstAmount; }
    public void setCommissionGstAmount(BigDecimal commissionGstAmount) { this.commissionGstAmount = commissionGstAmount; }

    public BigDecimal getTotalCommission() { return totalCommission; }
    public void setTotalCommission(BigDecimal totalCommission) { this.totalCommission = totalCommission; }

    public BigDecimal getGrossRoyalty() { return grossRoyalty; }
    public void setGrossRoyalty(BigDecimal grossRoyalty) { this.grossRoyalty = grossRoyalty; }

    public BigDecimal getTdsRate() { return tdsRate; }
    public void setTdsRate(BigDecimal tdsRate) { this.tdsRate = tdsRate; }

    public BigDecimal getTdsAmount() { return tdsAmount; }
    public void setTdsAmount(BigDecimal tdsAmount) { this.tdsAmount = tdsAmount; }

    public BigDecimal getAdjustmentAmount() { return adjustmentAmount; }
    public void setAdjustmentAmount(BigDecimal adjustmentAmount) { this.adjustmentAmount = adjustmentAmount; }

    public BigDecimal getNetPayableAmount() { return netPayableAmount; }
    public void setNetPayableAmount(BigDecimal netPayableAmount) { this.netPayableAmount = netPayableAmount; }

    public Integer getConfirmedTransactionsCount() { return confirmedTransactionsCount; }
    public void setConfirmedTransactionsCount(Integer confirmedTransactionsCount) { this.confirmedTransactionsCount = confirmedTransactionsCount; }

    public Integer getPayoutsCount() { return payoutsCount; }
    public void setPayoutsCount(Integer payoutsCount) { this.payoutsCount = payoutsCount; }

    public BigDecimal getPaidOutInPeriod() { return paidOutInPeriod; }
    public void setPaidOutInPeriod(BigDecimal paidOutInPeriod) { this.paidOutInPeriod = paidOutInPeriod; }

    public String getMaskedPan() { return maskedPan; }
    public void setMaskedPan(String maskedPan) { this.maskedPan = maskedPan; }

    public String getMaskedPayoutAccount() { return maskedPayoutAccount; }
    public void setMaskedPayoutAccount(String maskedPayoutAccount) { this.maskedPayoutAccount = maskedPayoutAccount; }

    public String getLineItemsJson() { return lineItemsJson; }
    public void setLineItemsJson(String lineItemsJson) { this.lineItemsJson = lineItemsJson; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Boolean getIsLatest() { return isLatest; }
    public void setIsLatest(Boolean isLatest) { this.isLatest = isLatest; }

    public Integer getSupersedesStatementId() { return supersedesStatementId; }
    public void setSupersedesStatementId(Integer supersedesStatementId) { this.supersedesStatementId = supersedesStatementId; }

    public String getCorrectionReason() { return correctionReason; }
    public void setCorrectionReason(String correctionReason) { this.correctionReason = correctionReason; }

    public String getSha256Digest() { return sha256Digest; }
    public void setSha256Digest(String sha256Digest) { this.sha256Digest = sha256Digest; }

    public User getIssuedBy() { return issuedBy; }
    public void setIssuedBy(User issuedBy) { this.issuedBy = issuedBy; }

    public LocalDateTime getIssuedAt() { return issuedAt; }
    public void setIssuedAt(LocalDateTime issuedAt) { this.issuedAt = issuedAt; }
}
