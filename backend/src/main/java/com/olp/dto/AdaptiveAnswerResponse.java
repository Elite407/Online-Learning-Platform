package com.olp.dto;

import java.math.BigDecimal;

public class AdaptiveAnswerResponse {
    private Integer questionId;
    private String evaluationStatus;
    private BigDecimal awardedMarks;
    private BigDecimal maxMarks;
    private String correctAnswer;
    private String feedback;
    private boolean sessionCompleted;

    public Integer getQuestionId() { return questionId; }
    public void setQuestionId(Integer questionId) { this.questionId = questionId; }
    public String getEvaluationStatus() { return evaluationStatus; }
    public void setEvaluationStatus(String evaluationStatus) { this.evaluationStatus = evaluationStatus; }
    public BigDecimal getAwardedMarks() { return awardedMarks; }
    public void setAwardedMarks(BigDecimal awardedMarks) { this.awardedMarks = awardedMarks; }
    public BigDecimal getMaxMarks() { return maxMarks; }
    public void setMaxMarks(BigDecimal maxMarks) { this.maxMarks = maxMarks; }
    public String getCorrectAnswer() { return correctAnswer; }
    public void setCorrectAnswer(String correctAnswer) { this.correctAnswer = correctAnswer; }
    public String getFeedback() { return feedback; }
    public void setFeedback(String feedback) { this.feedback = feedback; }
    public boolean isSessionCompleted() { return sessionCompleted; }
    public void setSessionCompleted(boolean sessionCompleted) { this.sessionCompleted = sessionCompleted; }
}
