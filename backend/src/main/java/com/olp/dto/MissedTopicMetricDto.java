package com.olp.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-topic cohort wrong rate and accuracy summary using topic tags from FR-I24 (Step 59 / FR-I46).
 */
public class MissedTopicMetricDto {

    private String topic;
    private int questionCount;
    private long totalAttempts;
    private long correctCount;
    private long missedCount;
    private double accuracyPercentage;
    private double wrongRatePercentage;
    private int ambiguousQuestionCount;
    private String severity; // CRITICAL, HIGH, MODERATE, LOW
    private List<Integer> topMissedQuestionIds = new ArrayList<>();
    private String topicQuestionBankLink;

    public MissedTopicMetricDto() {
    }

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public int getQuestionCount() {
        return questionCount;
    }

    public void setQuestionCount(int questionCount) {
        this.questionCount = questionCount;
    }

    public long getTotalAttempts() {
        return totalAttempts;
    }

    public void setTotalAttempts(long totalAttempts) {
        this.totalAttempts = totalAttempts;
    }

    public long getCorrectCount() {
        return correctCount;
    }

    public void setCorrectCount(long correctCount) {
        this.correctCount = correctCount;
    }

    public long getMissedCount() {
        return missedCount;
    }

    public void setMissedCount(long missedCount) {
        this.missedCount = missedCount;
    }

    public double getAccuracyPercentage() {
        return accuracyPercentage;
    }

    public void setAccuracyPercentage(double accuracyPercentage) {
        this.accuracyPercentage = accuracyPercentage;
    }

    public double getWrongRatePercentage() {
        return wrongRatePercentage;
    }

    public void setWrongRatePercentage(double wrongRatePercentage) {
        this.wrongRatePercentage = wrongRatePercentage;
    }

    public int getAmbiguousQuestionCount() {
        return ambiguousQuestionCount;
    }

    public void setAmbiguousQuestionCount(int ambiguousQuestionCount) {
        this.ambiguousQuestionCount = ambiguousQuestionCount;
    }

    public String getSeverity() {
        return severity;
    }

    public void setSeverity(String severity) {
        this.severity = severity;
    }

    public List<Integer> getTopMissedQuestionIds() {
        return topMissedQuestionIds;
    }

    public void setTopMissedQuestionIds(List<Integer> topMissedQuestionIds) {
        this.topMissedQuestionIds = topMissedQuestionIds != null ? topMissedQuestionIds : new ArrayList<>();
    }

    public String getTopicQuestionBankLink() {
        return topicQuestionBankLink;
    }

    public void setTopicQuestionBankLink(String topicQuestionBankLink) {
        this.topicQuestionBankLink = topicQuestionBankLink;
    }
}
