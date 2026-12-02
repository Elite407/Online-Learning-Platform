package com.olp.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Response DTO for FR-I54 AI Performance Trend Summaries (labeled "AI-generated" and gated by FR-I55).
 * Contains strictly anonymized cohort metrics with zero student PII.
 */
public class AiPerformanceSummaryResponse {

    private String summaryId;
    private Integer courseId;
    private String courseTitle;
    private String label = "AI-generated";
    private String reviewStatus = "DRAFT";
    private String mode;
    private boolean degraded;
    private String notice;
    private boolean cached;
    private LocalDateTime generatedAt;
    private LocalDateTime reviewedAt;
    private List<String> strengths = new ArrayList<>();
    private List<String> weakTopics = new ArrayList<>();
    private String atRiskSummary;
    private List<String> recommendedActions = new ArrayList<>();
    private String instructorNotes;
    private Map<String, Object> anonymizedMetrics = new LinkedHashMap<>();

    public AiPerformanceSummaryResponse() {
    }

    public String getSummaryId() {
        return summaryId;
    }

    public void setSummaryId(String summaryId) {
        this.summaryId = summaryId;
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

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public String getReviewStatus() {
        return reviewStatus;
    }

    public void setReviewStatus(String reviewStatus) {
        this.reviewStatus = reviewStatus;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public boolean isDegraded() {
        return degraded;
    }

    public void setDegraded(boolean degraded) {
        this.degraded = degraded;
    }

    public String getNotice() {
        return notice;
    }

    public void setNotice(String notice) {
        this.notice = notice;
    }

    public boolean isCached() {
        return cached;
    }

    public void setCached(boolean cached) {
        this.cached = cached;
    }

    public LocalDateTime getGeneratedAt() {
        return generatedAt;
    }

    public void setGeneratedAt(LocalDateTime generatedAt) {
        this.generatedAt = generatedAt;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(LocalDateTime reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public List<String> getStrengths() {
        return strengths;
    }

    public void setStrengths(List<String> strengths) {
        this.strengths = strengths != null ? new ArrayList<>(strengths) : new ArrayList<>();
    }

    public List<String> getWeakTopics() {
        return weakTopics;
    }

    public void setWeakTopics(List<String> weakTopics) {
        this.weakTopics = weakTopics != null ? new ArrayList<>(weakTopics) : new ArrayList<>();
    }

    public String getAtRiskSummary() {
        return atRiskSummary;
    }

    public void setAtRiskSummary(String atRiskSummary) {
        this.atRiskSummary = atRiskSummary;
    }

    public List<String> getRecommendedActions() {
        return recommendedActions;
    }

    public void setRecommendedActions(List<String> recommendedActions) {
        this.recommendedActions = recommendedActions != null ? new ArrayList<>(recommendedActions) : new ArrayList<>();
    }

    public String getInstructorNotes() {
        return instructorNotes;
    }

    public void setInstructorNotes(String instructorNotes) {
        this.instructorNotes = instructorNotes;
    }

    public Map<String, Object> getAnonymizedMetrics() {
        return anonymizedMetrics;
    }

    public void setAnonymizedMetrics(Map<String, Object> anonymizedMetrics) {
        this.anonymizedMetrics = anonymizedMetrics != null ? new LinkedHashMap<>(anonymizedMetrics) : new LinkedHashMap<>();
    }
}
