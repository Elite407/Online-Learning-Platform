package com.olp.dto;

import java.math.BigDecimal;

/**
 * Step 64 / FR-I72 — Per-course line item snapshotted inside an immutable payout & TDS statement.
 */
public class StatementCourseLineItemDto {

    private Integer courseId;
    private String courseTitle;
    private int transactionCount;
    private BigDecimal grossSales;
    private BigDecimal refundsAmount;
    private BigDecimal netSales;
    private BigDecimal totalCommission;
    private BigDecimal grossRoyalty;
    private BigDecimal tdsAmount;
    private BigDecimal netPayable;

    public StatementCourseLineItemDto() {}

    public StatementCourseLineItemDto(
            Integer courseId,
            String courseTitle,
            int transactionCount,
            BigDecimal grossSales,
            BigDecimal refundsAmount,
            BigDecimal netSales,
            BigDecimal totalCommission,
            BigDecimal grossRoyalty,
            BigDecimal tdsAmount,
            BigDecimal netPayable) {
        this.courseId = courseId;
        this.courseTitle = courseTitle;
        this.transactionCount = transactionCount;
        this.grossSales = grossSales;
        this.refundsAmount = refundsAmount;
        this.netSales = netSales;
        this.totalCommission = totalCommission;
        this.grossRoyalty = grossRoyalty;
        this.tdsAmount = tdsAmount;
        this.netPayable = netPayable;
    }

    public Integer getCourseId() { return courseId; }
    public void setCourseId(Integer courseId) { this.courseId = courseId; }

    public String getCourseTitle() { return courseTitle; }
    public void setCourseTitle(String courseTitle) { this.courseTitle = courseTitle; }

    public int getTransactionCount() { return transactionCount; }
    public void setTransactionCount(int transactionCount) { this.transactionCount = transactionCount; }

    public BigDecimal getGrossSales() { return grossSales; }
    public void setGrossSales(BigDecimal grossSales) { this.grossSales = grossSales; }

    public BigDecimal getRefundsAmount() { return refundsAmount; }
    public void setRefundsAmount(BigDecimal refundsAmount) { this.refundsAmount = refundsAmount; }

    public BigDecimal getNetSales() { return netSales; }
    public void setNetSales(BigDecimal netSales) { this.netSales = netSales; }

    public BigDecimal getTotalCommission() { return totalCommission; }
    public void setTotalCommission(BigDecimal totalCommission) { this.totalCommission = totalCommission; }

    public BigDecimal getGrossRoyalty() { return grossRoyalty; }
    public void setGrossRoyalty(BigDecimal grossRoyalty) { this.grossRoyalty = grossRoyalty; }

    public BigDecimal getTdsAmount() { return tdsAmount; }
    public void setTdsAmount(BigDecimal tdsAmount) { this.tdsAmount = tdsAmount; }

    public BigDecimal getNetPayable() { return netPayable; }
    public void setNetPayable(BigDecimal netPayable) { this.netPayable = netPayable; }
}
