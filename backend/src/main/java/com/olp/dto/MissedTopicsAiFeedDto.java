package com.olp.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Structured, token-efficient summary feed produced by FR-I46 to power FR-I54 (AI Summary)
 * and FR-I47 (Export Performance Reports).
 */
public class MissedTopicsAiFeedDto {

    private Integer courseId;
    private String courseTitle;
    private LocalDateTime generatedAt;
    private long totalEvaluatedResponses;
    private double overallCohortAccuracyPercentage;
    private double overallCohortWrongRatePercentage;
    private List<String> priorityReviewTopics = new ArrayList<>();
    private List<MissedTopicMetricDto> weakestTopics = new ArrayList<>();
    private List<MissedQuestionMetricDto> hardestQuestions = new ArrayList<>();
    private List<MissedQuestionMetricDto> flaggedAmbiguousQuestions = new ArrayList<>();
    private String summaryNarrative;

    public MissedTopicsAiFeedDto() {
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

    public LocalDateTime getGeneratedAt() {
        return generatedAt;
    }

    public void setGeneratedAt(LocalDateTime generatedAt) {
        this.generatedAt = generatedAt;
    }

    public long getTotalEvaluatedResponses() {
        return totalEvaluatedResponses;
    }

    public void setTotalEvaluatedResponses(long totalEvaluatedResponses) {
        this.totalEvaluatedResponses = totalEvaluatedResponses;
    }

    public double getOverallCohortAccuracyPercentage() {
        return overallCohortAccuracyPercentage;
    }

    public void setOverallCohortAccuracyPercentage(double overallCohortAccuracyPercentage) {
        this.overallCohortAccuracyPercentage = overallCohortAccuracyPercentage;
    }

    public double getOverallCohortWrongRatePercentage() {
        return overallCohortWrongRatePercentage;
    }

    public void setOverallCohortWrongRatePercentage(double overallCohortWrongRatePercentage) {
        this.overallCohortWrongRatePercentage = overallCohortWrongRatePercentage;
    }

    public List<String> getPriorityReviewTopics() {
        return priorityReviewTopics;
    }

    public void setPriorityReviewTopics(List<String> priorityReviewTopics) {
        this.priorityReviewTopics = priorityReviewTopics != null ? priorityReviewTopics : new ArrayList<>();
    }

    public List<MissedTopicMetricDto> getWeakestTopics() {
        return weakestTopics;
    }

    public void setWeakestTopics(List<MissedTopicMetricDto> weakestTopics) {
        this.weakestTopics = weakestTopics != null ? weakestTopics : new ArrayList<>();
    }

    public List<MissedQuestionMetricDto> getHardestQuestions() {
        return hardestQuestions;
    }

    public void setHardestQuestions(List<MissedQuestionMetricDto> hardestQuestions) {
        this.hardestQuestions = hardestQuestions != null ? hardestQuestions : new ArrayList<>();
    }

    public List<MissedQuestionMetricDto> getFlaggedAmbiguousQuestions() {
        return flaggedAmbiguousQuestions;
    }

    public void setFlaggedAmbiguousQuestions(List<MissedQuestionMetricDto> flaggedAmbiguousQuestions) {
        this.flaggedAmbiguousQuestions = flaggedAmbiguousQuestions != null ? flaggedAmbiguousQuestions : new ArrayList<>();
    }

    public String getSummaryNarrative() {
        return summaryNarrative;
    }

    public void setSummaryNarrative(String summaryNarrative) {
        this.summaryNarrative = summaryNarrative;
    }
}
