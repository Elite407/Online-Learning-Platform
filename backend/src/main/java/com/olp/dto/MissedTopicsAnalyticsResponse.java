package com.olp.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Full response for Step 59 / FR-I46 — Commonly Missed Topics & Questions Analytics.
 */
public class MissedTopicsAnalyticsResponse {

    private Integer courseId;
    private String courseTitle;
    private String assessmentType; // ALL, QUIZ, EXAM
    private Integer assessmentId;
    private boolean publishedOnly;
    private String startDate;
    private String endDate;
    private int topN;
    private double ambiguousAccuracyThreshold;
    private int minAttemptsForAmbiguityFlag;

    // Overall cohort KPIs
    private int totalQuestionsAnalyzed;
    private int totalTopicsAnalyzed;
    private long totalEvaluatedResponses;
    private double overallAccuracyPercentage;
    private double overallWrongRatePercentage;
    private int ambiguousQuestionsCount;

    // Ranked Top-N insights
    private List<MissedTopicMetricDto> topMissedTopics = new ArrayList<>();
    private List<MissedTopicMetricDto> topMissedTags = new ArrayList<>();
    private List<MissedQuestionMetricDto> topMissedQuestions = new ArrayList<>();
    private List<MissedQuestionMetricDto> possiblyAmbiguousQuestions = new ArrayList<>();

    // Pre-packaged feed for FR-I54 AI Summary
    private MissedTopicsAiFeedDto aiSummaryFeed;

    public MissedTopicsAnalyticsResponse() {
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

    public boolean isPublishedOnly() {
        return publishedOnly;
    }

    public void setPublishedOnly(boolean publishedOnly) {
        this.publishedOnly = publishedOnly;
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

    public int getTopN() {
        return topN;
    }

    public void setTopN(int topN) {
        this.topN = topN;
    }

    public double getAmbiguousAccuracyThreshold() {
        return ambiguousAccuracyThreshold;
    }

    public void setAmbiguousAccuracyThreshold(double ambiguousAccuracyThreshold) {
        this.ambiguousAccuracyThreshold = ambiguousAccuracyThreshold;
    }

    public int getMinAttemptsForAmbiguityFlag() {
        return minAttemptsForAmbiguityFlag;
    }

    public void setMinAttemptsForAmbiguityFlag(int minAttemptsForAmbiguityFlag) {
        this.minAttemptsForAmbiguityFlag = minAttemptsForAmbiguityFlag;
    }

    public int getTotalQuestionsAnalyzed() {
        return totalQuestionsAnalyzed;
    }

    public void setTotalQuestionsAnalyzed(int totalQuestionsAnalyzed) {
        this.totalQuestionsAnalyzed = totalQuestionsAnalyzed;
    }

    public int getTotalTopicsAnalyzed() {
        return totalTopicsAnalyzed;
    }

    public void setTotalTopicsAnalyzed(int totalTopicsAnalyzed) {
        this.totalTopicsAnalyzed = totalTopicsAnalyzed;
    }

    public long getTotalEvaluatedResponses() {
        return totalEvaluatedResponses;
    }

    public void setTotalEvaluatedResponses(long totalEvaluatedResponses) {
        this.totalEvaluatedResponses = totalEvaluatedResponses;
    }

    public double getOverallAccuracyPercentage() {
        return overallAccuracyPercentage;
    }

    public void setOverallAccuracyPercentage(double overallAccuracyPercentage) {
        this.overallAccuracyPercentage = overallAccuracyPercentage;
    }

    public double getOverallWrongRatePercentage() {
        return overallWrongRatePercentage;
    }

    public void setOverallWrongRatePercentage(double overallWrongRatePercentage) {
        this.overallWrongRatePercentage = overallWrongRatePercentage;
    }

    public int getAmbiguousQuestionsCount() {
        return ambiguousQuestionsCount;
    }

    public void setAmbiguousQuestionsCount(int ambiguousQuestionsCount) {
        this.ambiguousQuestionsCount = ambiguousQuestionsCount;
    }

    public List<MissedTopicMetricDto> getTopMissedTopics() {
        return topMissedTopics;
    }

    public void setTopMissedTopics(List<MissedTopicMetricDto> topMissedTopics) {
        this.topMissedTopics = topMissedTopics != null ? topMissedTopics : new ArrayList<>();
    }

    public List<MissedTopicMetricDto> getTopMissedTags() {
        return topMissedTags;
    }

    public void setTopMissedTags(List<MissedTopicMetricDto> topMissedTags) {
        this.topMissedTags = topMissedTags != null ? topMissedTags : new ArrayList<>();
    }

    public List<MissedQuestionMetricDto> getTopMissedQuestions() {
        return topMissedQuestions;
    }

    public void setTopMissedQuestions(List<MissedQuestionMetricDto> topMissedQuestions) {
        this.topMissedQuestions = topMissedQuestions != null ? topMissedQuestions : new ArrayList<>();
    }

    public List<MissedQuestionMetricDto> getPossiblyAmbiguousQuestions() {
        return possiblyAmbiguousQuestions;
    }

    public void setPossiblyAmbiguousQuestions(List<MissedQuestionMetricDto> possiblyAmbiguousQuestions) {
        this.possiblyAmbiguousQuestions = possiblyAmbiguousQuestions != null ? possiblyAmbiguousQuestions : new ArrayList<>();
    }

    public MissedTopicsAiFeedDto getAiSummaryFeed() {
        return aiSummaryFeed;
    }

    public void setAiSummaryFeed(MissedTopicsAiFeedDto aiSummaryFeed) {
        this.aiSummaryFeed = aiSummaryFeed;
    }
}
