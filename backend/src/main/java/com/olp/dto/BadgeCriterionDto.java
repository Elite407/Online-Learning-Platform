package com.olp.dto;

/**
 * Step 65 / FR-I51 — Configurable badge unlock criterion for a course.
 * metricType: POINTS, STREAK_DAYS, QUIZZES_PASSED, EXAMS_PASSED, LECTURES_COMPLETED.
 */
public class BadgeCriterionDto {

    private String badgeCode;
    private String metricType;
    private Integer threshold;
    private boolean enabled = true;

    public BadgeCriterionDto() {}

    public BadgeCriterionDto(String badgeCode, String metricType, Integer threshold, boolean enabled) {
        this.badgeCode = badgeCode;
        this.metricType = metricType;
        this.threshold = threshold;
        this.enabled = enabled;
    }

    public String getBadgeCode() { return badgeCode; }
    public void setBadgeCode(String badgeCode) { this.badgeCode = badgeCode; }

    public String getMetricType() { return metricType; }
    public void setMetricType(String metricType) { this.metricType = metricType; }

    public Integer getThreshold() { return threshold; }
    public void setThreshold(Integer threshold) { this.threshold = threshold; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
}
