package com.olp.dto;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Full Instructor Earnings Summary dashboard payload (Step 61 / FR-I48).
 * Guarantees exact ledger reconciliation: netEarnings = totalSales - totalRefunds - totalCommission - totalTaxes.
 */
public class EarningsSummaryResponse {

    private Integer instructorId;
    private String instructorName;
    private Integer courseIdFilter;
    private String period;     // ALL, TODAY, 7D, 30D, 90D, MTD, QTD, YTD, 1Y, CUSTOM
    private String groupBy;    // DAY, WEEK, MONTH
    private String startDate;
    private String endDate;
    private String currency = "INR";

    // Core reconciled totals (FR-I48: earnings = sales - refunds - commission - taxes)
    private BigDecimal totalSales = BigDecimal.ZERO;
    private BigDecimal totalRefunds = BigDecimal.ZERO;
    private BigDecimal pendingRefunds = BigDecimal.ZERO;
    private BigDecimal totalCommission = BigDecimal.ZERO;
    private BigDecimal totalCommissionTax = BigDecimal.ZERO;
    private BigDecimal totalWithholdingTax = BigDecimal.ZERO;
    private BigDecimal totalTaxes = BigDecimal.ZERO;
    private BigDecimal netEarnings = BigDecimal.ZERO;

    // Informational GST included in tax-inclusive checkout amounts
    private BigDecimal inclusiveSalesGst = BigDecimal.ZERO;

    // Payout settlement state summary
    private BigDecimal paidOutAmount = BigDecimal.ZERO;
    private BigDecimal unpaidBalanceAmount = BigDecimal.ZERO;
    private BigDecimal haltedAmount = BigDecimal.ZERO;
    private BigDecimal outstandingRefundDebt = BigDecimal.ZERO;

    // Volume KPIs (confirmed FR-PG04 payments only)
    private long confirmedTransactionsCount;
    private long refundedTransactionsCount;
    private int coursesWithSalesCount;

    // Dashboard breakdowns
    private List<CourseEarningsBreakdownDto> courseBreakdowns = new ArrayList<>();
    private List<EarningsPeriodPointDto> periodSeries = new ArrayList<>();

    public EarningsSummaryResponse() {
    }

    public Integer getInstructorId() {
        return instructorId;
    }

    public void setInstructorId(Integer instructorId) {
        this.instructorId = instructorId;
    }

    public String getInstructorName() {
        return instructorName;
    }

    public void setInstructorName(String instructorName) {
        this.instructorName = instructorName;
    }

    public Integer getCourseIdFilter() {
        return courseIdFilter;
    }

    public void setCourseIdFilter(Integer courseIdFilter) {
        this.courseIdFilter = courseIdFilter;
    }

    public String getPeriod() {
        return period;
    }

    public void setPeriod(String period) {
        this.period = period;
    }

    public String getGroupBy() {
        return groupBy;
    }

    public void setGroupBy(String groupBy) {
        this.groupBy = groupBy;
    }

    public String getStartDate() {
        return startDate;
    }

    public void setStartDate(String startDate) {
        this.startDate = startDate;
    }

    public String getEndDate() {
        return endDate;
    }

    public void setEndDate(String endDate) {
        this.endDate = endDate;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public BigDecimal getTotalSales() {
        return totalSales;
    }

    public void setTotalSales(BigDecimal totalSales) {
        this.totalSales = totalSales;
    }

    public BigDecimal getTotalRefunds() {
        return totalRefunds;
    }

    public void setTotalRefunds(BigDecimal totalRefunds) {
        this.totalRefunds = totalRefunds;
    }

    public BigDecimal getPendingRefunds() {
        return pendingRefunds;
    }

    public void setPendingRefunds(BigDecimal pendingRefunds) {
        this.pendingRefunds = pendingRefunds;
    }

    public BigDecimal getTotalCommission() {
        return totalCommission;
    }

    public void setTotalCommission(BigDecimal totalCommission) {
        this.totalCommission = totalCommission;
    }

    public BigDecimal getTotalCommissionTax() {
        return totalCommissionTax;
    }

    public void setTotalCommissionTax(BigDecimal totalCommissionTax) {
        this.totalCommissionTax = totalCommissionTax;
    }

    public BigDecimal getTotalWithholdingTax() {
        return totalWithholdingTax;
    }

    public void setTotalWithholdingTax(BigDecimal totalWithholdingTax) {
        this.totalWithholdingTax = totalWithholdingTax;
    }

    public BigDecimal getTotalTaxes() {
        return totalTaxes;
    }

    public void setTotalTaxes(BigDecimal totalTaxes) {
        this.totalTaxes = totalTaxes;
    }

    public BigDecimal getNetEarnings() {
        return netEarnings;
    }

    public void setNetEarnings(BigDecimal netEarnings) {
        this.netEarnings = netEarnings;
    }

    public BigDecimal getInclusiveSalesGst() {
        return inclusiveSalesGst;
    }

    public void setInclusiveSalesGst(BigDecimal inclusiveSalesGst) {
        this.inclusiveSalesGst = inclusiveSalesGst;
    }

    public BigDecimal getPaidOutAmount() {
        return paidOutAmount;
    }

    public void setPaidOutAmount(BigDecimal paidOutAmount) {
        this.paidOutAmount = paidOutAmount;
    }

    public BigDecimal getUnpaidBalanceAmount() {
        return unpaidBalanceAmount;
    }

    public void setUnpaidBalanceAmount(BigDecimal unpaidBalanceAmount) {
        this.unpaidBalanceAmount = unpaidBalanceAmount;
    }

    public BigDecimal getHaltedAmount() {
        return haltedAmount;
    }

    public void setHaltedAmount(BigDecimal haltedAmount) {
        this.haltedAmount = haltedAmount;
    }

    public BigDecimal getOutstandingRefundDebt() {
        return outstandingRefundDebt;
    }

    public void setOutstandingRefundDebt(BigDecimal outstandingRefundDebt) {
        this.outstandingRefundDebt = outstandingRefundDebt;
    }

    public long getConfirmedTransactionsCount() {
        return confirmedTransactionsCount;
    }

    public void setConfirmedTransactionsCount(long confirmedTransactionsCount) {
        this.confirmedTransactionsCount = confirmedTransactionsCount;
    }

    public long getRefundedTransactionsCount() {
        return refundedTransactionsCount;
    }

    public void setRefundedTransactionsCount(long refundedTransactionsCount) {
        this.refundedTransactionsCount = refundedTransactionsCount;
    }

    public int getCoursesWithSalesCount() {
        return coursesWithSalesCount;
    }

    public void setCoursesWithSalesCount(int coursesWithSalesCount) {
        this.coursesWithSalesCount = coursesWithSalesCount;
    }

    public List<CourseEarningsBreakdownDto> getCourseBreakdowns() {
        return courseBreakdowns;
    }

    public void setCourseBreakdowns(List<CourseEarningsBreakdownDto> courseBreakdowns) {
        this.courseBreakdowns = courseBreakdowns != null ? courseBreakdowns : new ArrayList<>();
    }

    public List<EarningsPeriodPointDto> getPeriodSeries() {
        return periodSeries;
    }

    public void setPeriodSeries(List<EarningsPeriodPointDto> periodSeries) {
        this.periodSeries = periodSeries != null ? periodSeries : new ArrayList<>();
    }
}
