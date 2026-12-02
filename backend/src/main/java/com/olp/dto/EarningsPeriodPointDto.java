package com.olp.dto;

import java.math.BigDecimal;

/**
 * Period-bucketed earnings time-series data point (DAY / WEEK / MONTH) for FR-I48 dashboard charts.
 */
public class EarningsPeriodPointDto {

    private String periodLabel; // e.g. 2026-12-01, 2026-W49, or 2026-12
    private long transactionCount;
    private long refundedCount;
    private BigDecimal sales = BigDecimal.ZERO;
    private BigDecimal refunds = BigDecimal.ZERO;
    private BigDecimal commission = BigDecimal.ZERO;
    private BigDecimal taxes = BigDecimal.ZERO;
    private BigDecimal netEarnings = BigDecimal.ZERO;

    public EarningsPeriodPointDto() {
    }

    public EarningsPeriodPointDto(
            String periodLabel,
            long transactionCount,
            long refundedCount,
            BigDecimal sales,
            BigDecimal refunds,
            BigDecimal commission,
            BigDecimal taxes,
            BigDecimal netEarnings) {
        this.periodLabel = periodLabel;
        this.transactionCount = transactionCount;
        this.refundedCount = refundedCount;
        this.sales = sales;
        this.refunds = refunds;
        this.commission = commission;
        this.taxes = taxes;
        this.netEarnings = netEarnings;
    }

    public String getPeriodLabel() {
        return periodLabel;
    }

    public void setPeriodLabel(String periodLabel) {
        this.periodLabel = periodLabel;
    }

    public long getTransactionCount() {
        return transactionCount;
    }

    public void setTransactionCount(long transactionCount) {
        this.transactionCount = transactionCount;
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

    public BigDecimal getCommission() {
        return commission;
    }

    public void setCommission(BigDecimal commission) {
        this.commission = commission;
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
}
