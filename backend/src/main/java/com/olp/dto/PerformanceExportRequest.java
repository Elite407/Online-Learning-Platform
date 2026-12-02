package com.olp.dto;

/**
 * Request payload for exporting course performance reports in CSV or PDF (Step 60 / FR-I47).
 */
public class PerformanceExportRequest {

    private String format = "CSV"; // CSV or PDF
    private String assessmentType = "ALL"; // ALL, QUIZ, EXAM
    private Integer assessmentId;
    private String startDate; // yyyy-MM-dd or ISO date-time
    private String endDate;   // yyyy-MM-dd or ISO date-time
    private Boolean publishedOnly = true;
    private Boolean includeCompletionMetrics = true;
    private Boolean includeMissedTopics = true;
    private Integer topNMissedTopics = 10;
    private Boolean forceAsync = false;

    public PerformanceExportRequest() {
    }

    public String getFormat() {
        return format;
    }

    public void setFormat(String format) {
        this.format = format;
    }

    public String getAssessmentType() {
        return assessmentType;
    }

    public void setAssessmentType(String assessmentType) {
        this.assessmentType = assessmentType;
    }

    public Integer getAssessmentId() {
        return assessmentId;
    }

    public void setAssessmentId(Integer assessmentId) {
        this.assessmentId = assessmentId;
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

    public Boolean getPublishedOnly() {
        return publishedOnly;
    }

    public void setPublishedOnly(Boolean publishedOnly) {
        this.publishedOnly = publishedOnly;
    }

    public Boolean getIncludeCompletionMetrics() {
        return includeCompletionMetrics;
    }

    public void setIncludeCompletionMetrics(Boolean includeCompletionMetrics) {
        this.includeCompletionMetrics = includeCompletionMetrics;
    }

    public Boolean getIncludeMissedTopics() {
        return includeMissedTopics;
    }

    public void setIncludeMissedTopics(Boolean includeMissedTopics) {
        this.includeMissedTopics = includeMissedTopics;
    }

    public Integer getTopNMissedTopics() {
        return topNMissedTopics;
    }

    public void setTopNMissedTopics(Integer topNMissedTopics) {
        this.topNMissedTopics = topNMissedTopics;
    }

    public Boolean getForceAsync() {
        return forceAsync;
    }

    public void setForceAsync(Boolean forceAsync) {
        this.forceAsync = forceAsync;
    }
}
