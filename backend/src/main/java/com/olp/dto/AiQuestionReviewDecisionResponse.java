package com.olp.dto;

/**
 * Response DTO for FR-I55 review decisions (EDIT, ACCEPT, REJECT) on an AI question draft.
 */
public class AiQuestionReviewDecisionResponse {

    private String draftId;
    private String reviewStatus;
    private boolean persisted;
    private String targetType;
    private Integer questionId;
    private Integer quizId;
    private Integer quizQuestionId;
    private String origin;
    private Boolean isBankQuestion;
    private AiQuestionDraftDto draft;
    private String message;

    public AiQuestionReviewDecisionResponse() {
    }

    public String getDraftId() {
        return draftId;
    }

    public void setDraftId(String draftId) {
        this.draftId = draftId;
    }

    public String getReviewStatus() {
        return reviewStatus;
    }

    public void setReviewStatus(String reviewStatus) {
        this.reviewStatus = reviewStatus;
    }

    public boolean isPersisted() {
        return persisted;
    }

    public void setPersisted(boolean persisted) {
        this.persisted = persisted;
    }

    public String getTargetType() {
        return targetType;
    }

    public void setTargetType(String targetType) {
        this.targetType = targetType;
    }

    public Integer getQuestionId() {
        return questionId;
    }

    public void setQuestionId(Integer questionId) {
        this.questionId = questionId;
    }

    public Integer getQuizId() {
        return quizId;
    }

    public void setQuizId(Integer quizId) {
        this.quizId = quizId;
    }

    public Integer getQuizQuestionId() {
        return quizQuestionId;
    }

    public void setQuizQuestionId(Integer quizQuestionId) {
        this.quizQuestionId = quizQuestionId;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }

    public Boolean getIsBankQuestion() {
        return isBankQuestion;
    }

    public void setIsBankQuestion(Boolean isBankQuestion) {
        this.isBankQuestion = isBankQuestion;
    }

    public AiQuestionDraftDto getDraft() {
        return draft;
    }

    public void setDraft(AiQuestionDraftDto draft) {
        this.draft = draft;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
