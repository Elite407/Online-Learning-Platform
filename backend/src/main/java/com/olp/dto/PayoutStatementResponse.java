package com.olp.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Step 64 / FR-I72 — Immutable Instructor Payout & TDS Statement DTO (DR-PY06, FR-A25).
 */
public class PayoutStatementResponse {

    private Integer id;
    private String statementNumber;
    private String statementSeriesKey;
    private Integer versionNumber;
    private String status; // ISSUED or SUPERSEDED
    private boolean latest;
    private boolean immutable;
    private Integer supersedesStatementId;
    private String correctionReason;
    private Integer instructorId;
    private String instructorName;
    private String instructorEmail;
    private String periodType;
    private String periodLabel;
    private LocalDateTime periodStart;
    private LocalDateTime periodEnd;
    private String currency;
    private BigDecimal grossSales;
    private BigDecimal refundsAmount;
    private BigDecimal netSales;
    private BigDecimal commissionRate;
    private BigDecimal baseCommission;
    private BigDecimal commissionGstRate;
    private BigDecimal commissionGstAmount;
    private BigDecimal totalCommission;
    private BigDecimal grossRoyalty;
    private BigDecimal tdsRate;
    private BigDecimal tdsAmount;
    private BigDecimal adjustmentAmount;
    private BigDecimal netPayableAmount;
    private Integer confirmedTransactionsCount;
    private Integer payoutsCount;
    private BigDecimal paidOutInPeriod;
    private String maskedPan;
    private String maskedPayoutAccount;
    private String sha256Digest;
    private String issuedByName;
    private LocalDateTime issuedAt;
    private String pdfDownloadUrl;
    private List<StatementCourseLineItemDto> courseLineItems;

    public PayoutStatementResponse() {}

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public String getStatementNumber() { return statementNumber; }
    public void setStatementNumber(String statementNumber) { this.statementNumber = statementNumber; }

    public String getStatementSeriesKey() { return statementSeriesKey; }
    public void setStatementSeriesKey(String statementSeriesKey) { this.statementSeriesKey = statementSeriesKey; }

    public Integer getVersionNumber() { return versionNumber; }
    public void setVersionNumber(Integer versionNumber) { this.versionNumber = versionNumber; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public boolean isLatest() { return latest; }
    public void setLatest(boolean latest) { this.latest = latest; }

    public boolean isImmutable() { return immutable; }
    public void setImmutable(boolean immutable) { this.immutable = immutable; }

    public Integer getSupersedesStatementId() { return supersedesStatementId; }
    public void setSupersedesStatementId(Integer supersedesStatementId) { this.supersedesStatementId = supersedesStatementId; }

    public String getCorrectionReason() { return correctionReason; }
    public void setCorrectionReason(String correctionReason) { this.correctionReason = correctionReason; }

    public Integer getInstructorId() { return instructorId; }
    public void setInstructorId(Integer instructorId) { this.instructorId = instructorId; }

    public String getInstructorName() { return instructorName; }
    public void setInstructorName(String instructorName) { this.instructorName = instructorName; }

    public String getInstructorEmail() { return instructorEmail; }
    public void setInstructorEmail(String instructorEmail) { this.instructorEmail = instructorEmail; }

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

    public String getSha256Digest() { return sha256Digest; }
    public void setSha256Digest(String sha256Digest) { this.sha256Digest = sha256Digest; }

    public String getIssuedByName() { return issuedByName; }
    public void setIssuedByName(String issuedByName) { this.issuedByName = issuedByName; }

    public LocalDateTime getIssuedAt() { return issuedAt; }
    public void setIssuedAt(LocalDateTime issuedAt) { this.issuedAt = issuedAt; }

    public String getPdfDownloadUrl() { return pdfDownloadUrl; }
    public void setPdfDownloadUrl(String pdfDownloadUrl) { this.pdfDownloadUrl = pdfDownloadUrl; }

    public List<StatementCourseLineItemDto> getCourseLineItems() { return courseLineItems; }
    public void setCourseLineItems(List<StatementCourseLineItemDto> courseLineItems) { this.courseLineItems = courseLineItems; }
}
