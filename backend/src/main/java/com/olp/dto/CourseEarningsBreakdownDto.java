package com.olp.dto;

import java.math.BigDecimal;

/**
 * Per-course earnings breakdown: netEarnings = sales - refunds - commission - taxes (Step 61 / FR-I48).
 */
public class CourseEarningsBreakdownDto {

    private Integer courseId;
    private String courseTitle;
    private long confirmedSalesCount;
    private long refundedCount;
    private BigDecimal sales = BigDecimal.ZERO;
    private BigDecimal refunds = BigDecimal.ZERO;
    private BigDecimal pendingRefunds = BigDecimal.ZERO;
    private BigDecimal commission = BigDecimal.ZERO;
    private BigDecimal commissionTax = BigDecimal.ZERO;
    private BigDecimal withholdingTax = BigDecimal.ZERO;
    private BigDecimal taxes = BigDecimal.ZERO;
    private BigDecimal netEarnings = BigDecimal.ZERO;
    private double shareOfTotalEarningsPercentage;

    public CourseEarningsBreakdownDto() {
    }

    public Integer getCourseId() {
        return courseId;
    }

    public void setCourseId(Integer courseId) {
        this.courseId = courseId;
    }

    public String getCourseTitle() {
        return courseTitle;
    }

    public void setCourseTitle(String courseTitle) {
        this.courseTitle = courseTitle;
    }

    public long getConfirmedSalesCount() {
        return confirmedSalesCount;
    }

    public void setConfirmedSalesCount(long confirmedSalesCount) {
        this.confirmedSalesCount = confirmedSalesCount;
    }

    public long getRefundedCount() {
        return refundedCount;
    }

    public void setRefundedCount(long refundedCount) {
        this.refundedCount = refundedCount;
    }

    public BigDecimal getSales() {
        return sales;
    }

    public void setSales(BigDecimal sales) {
        this.sales = sales;
    }

    public BigDecimal getRefunds() {
        return refunds;
    }

    public void setRefunds(BigDecimal refunds) {
        this.refunds = refunds;
    }

    public BigDecimal getPendingRefunds() {
        return pendingRefunds;
    }

    public void setPendingRefunds(BigDecimal pendingRefunds) {
        this.pendingRefunds = pendingRefunds;
    }

    public BigDecimal getCommission() {
        return commission;
    }

    public void setCommission(BigDecimal commission) {
        this.commission = commission;
    }

    public BigDecimal getCommissionTax() {
        return commissionTax;
    }

    public void setCommissionTax(BigDecimal commissionTax) {
        this.commissionTax = commissionTax;
    }

    public BigDecimal getWithholdingTax() {
        return withholdingTax;
    }

    public void setWithholdingTax(BigDecimal withholdingTax) {
        this.withholdingTax = withholdingTax;
    }

    public BigDecimal getTaxes() {
        return taxes;
    }

    public void setTaxes(BigDecimal taxes) {
        this.taxes = taxes;
    }

    public BigDecimal getNetEarnings() {
        return netEarnings;
    }

    public void setNetEarnings(BigDecimal netEarnings) {
        this.netEarnings = netEarnings;
    }

    public double getShareOfTotalEarningsPercentage() {
        return shareOfTotalEarningsPercentage;
    }

    public void setShareOfTotalEarningsPercentage(double shareOfTotalEarningsPercentage) {
        this.shareOfTotalEarningsPercentage = shareOfTotalEarningsPercentage;
    }
}
