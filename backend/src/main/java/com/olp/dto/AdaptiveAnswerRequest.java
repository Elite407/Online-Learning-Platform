package com.olp.dto;

import jakarta.validation.constraints.NotNull;

public class AdaptiveAnswerRequest {
    @NotNull
    private Integer questionId;
    private String submittedAnswer;
    private Integer responseSeconds;

    public Integer getQuestionId() { return questionId; }
    public void setQuestionId(Integer questionId) { this.questionId = questionId; }
    public String getSubmittedAnswer() { return submittedAnswer; }
    public void setSubmittedAnswer(String submittedAnswer) { this.submittedAnswer = submittedAnswer; }
    public Integer getResponseSeconds() { return responseSeconds; }
    public void setResponseSeconds(Integer responseSeconds) { this.responseSeconds = responseSeconds; }
}
