package com.olp.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-question accuracy, wrong rate, ambiguity flagging, and question bank links (Step 59 / FR-I46).
 */
public class MissedQuestionMetricDto {

    private Integer questionId;
    private String questionText;
    private String questionType;
    private String topic;
    private List<String> tags = new ArrayList<>();
    private String difficulty;
    private String assessmentScope; // QUIZ, EXAM, or MIXED

    private long totalAttempts;
    private long correctCount;
    private long partiallyCorrectCount;
    private long incorrectCount;
    private long unansweredCount;
    private long missedCount;
    private long pendingGradingCount;

    private double accuracyPercentage;
    private double wrongRatePercentage;
    private double averageMarksPercentage;

    private boolean possiblyAmbiguous;
    private List<String> ambiguityReasons = new ArrayList<>();
    private int reportedCount;

    // Direct links to FR-I24 Question Bank & version history
    private String questionLink;
    private String questionVersionsLink;
    private String courseQuestionBankLink;

    public MissedQuestionMetricDto() {
    }

    public Integer getQuestionId() {
        return questionId;
    }

    public void setQuestionId(Integer questionId) {
        this.questionId = questionId;
    }

    public String getQuestionText() {
        return questionText;
    }

    public void setQuestionText(String questionText) {
        this.questionText = questionText;
    }

    public String getQuestionType() {
        return questionType;
    }

    public void setQuestionType(String questionType) {
        this.questionType = questionType;
    }

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags != null ? tags : new ArrayList<>();
    }

    public String getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(String difficulty) {
        this.difficulty = difficulty;
    }

    public String getAssessmentScope() {
        return assessmentScope;
    }

    public void setAssessmentScope(String assessmentScope) {
        this.assessmentScope = assessmentScope;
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

    public long getPartiallyCorrectCount() {
        return partiallyCorrectCount;
    }

    public void setPartiallyCorrectCount(long partiallyCorrectCount) {
        this.partiallyCorrectCount = partiallyCorrectCount;
    }

    public long getIncorrectCount() {
        return incorrectCount;
    }

    public void setIncorrectCount(long incorrectCount) {
        this.incorrectCount = incorrectCount;
    }

    public long getUnansweredCount() {
        return unansweredCount;
    }

    public void setUnansweredCount(long unansweredCount) {
        this.unansweredCount = unansweredCount;
    }

    public long getMissedCount() {
        return missedCount;
    }

    public void setMissedCount(long missedCount) {
        this.missedCount = missedCount;
    }

    public long getPendingGradingCount() {
        return pendingGradingCount;
    }

    public void setPendingGradingCount(long pendingGradingCount) {
        this.pendingGradingCount = pendingGradingCount;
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

    public double getAverageMarksPercentage() {
        return averageMarksPercentage;
    }

    public void setAverageMarksPercentage(double averageMarksPercentage) {
        this.averageMarksPercentage = averageMarksPercentage;
    }

    public boolean isPossiblyAmbiguous() {
        return possiblyAmbiguous;
    }

    public void setPossiblyAmbiguous(boolean possiblyAmbiguous) {
        this.possiblyAmbiguous = possiblyAmbiguous;
    }

    public List<String> getAmbiguityReasons() {
        return ambiguityReasons;
    }

    public void setAmbiguityReasons(List<String> ambiguityReasons) {
        this.ambiguityReasons = ambiguityReasons != null ? ambiguityReasons : new ArrayList<>();
    }

    public int getReportedCount() {
        return reportedCount;
    }

    public void setReportedCount(int reportedCount) {
        this.reportedCount = reportedCount;
    }

    public String getQuestionLink() {
        return questionLink;
    }

    public void setQuestionLink(String questionLink) {
        this.questionLink = questionLink;
    }

    public String getQuestionVersionsLink() {
        return questionVersionsLink;
    }

    public void setQuestionVersionsLink(String questionVersionsLink) {
        this.questionVersionsLink = questionVersionsLink;
    }

    public String getCourseQuestionBankLink() {
        return courseQuestionBankLink;
    }

    public void setCourseQuestionBankLink(String courseQuestionBankLink) {
        this.courseQuestionBankLink = courseQuestionBankLink;
    }
}
