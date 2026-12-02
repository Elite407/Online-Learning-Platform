package com.olp.dto;

/**
 * Step 64 / FR-I72 — Request to generate an immutable instructor payout & TDS statement for a period.
 * Accepts either month ("YYYY-MM") or explicit startDate + endDate with optional periodType.
 */
public class PayoutStatementGenerateRequest {

    private Integer instructorId; // Optional; admin-only when targeting another instructor
    private String periodType;    // MONTHLY, QUARTERLY, FINANCIAL_YEAR, CUSTOM
    private String month;         // Convenience format: YYYY-MM (e.g., "2026-11")
    private String startDate;     // ISO date (YYYY-MM-DD) or ISO datetime
    private String endDate;       // ISO date (YYYY-MM-DD) or ISO datetime

    public PayoutStatementGenerateRequest() {}

    public Integer getInstructorId() { return instructorId; }
    public void setInstructorId(Integer instructorId) { this.instructorId = instructorId; }

    public String getPeriodType() { return periodType; }
    public void setPeriodType(String periodType) { this.periodType = periodType; }

    public String getMonth() { return month; }
    public void setMonth(String month) { this.month = month; }

    public String getStartDate() { return startDate; }
    public void setStartDate(String startDate) { this.startDate = startDate; }

    public String getEndDate() { return endDate; }
    public void setEndDate(String endDate) { this.endDate = endDate; }
}
