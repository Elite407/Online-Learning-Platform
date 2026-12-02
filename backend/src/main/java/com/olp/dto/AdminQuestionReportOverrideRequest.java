package com.olp.dto;

import com.olp.entity.QuestionCorrectionPolicy;
import com.olp.entity.ReportedQuestionReviewAction;

/**
 * ADM-040 (FR-A16): Admin override/finalization payload for a disputed or escalated question report.
 */
public class AdminQuestionReportOverrideRequest {

    private ReportedQuestionReviewAction action;
    private String comment;
    private boolean applyRegrade;
    private QuestionCorrectionPolicy correctionPolicy;
    private Boolean notifyStudents = Boolean.TRUE;

    public AdminQuestionReportOverrideRequest() {}

    public ReportedQuestionReviewAction getAction() { return action; }
    public void setAction(ReportedQuestionReviewAction action) { this.action = action; }

    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }

    public boolean isApplyRegrade() { return applyRegrade; }
    public void setApplyRegrade(boolean applyRegrade) { this.applyRegrade = applyRegrade; }

    public QuestionCorrectionPolicy getCorrectionPolicy() { return correctionPolicy; }
    public void setCorrectionPolicy(QuestionCorrectionPolicy correctionPolicy) { this.correctionPolicy = correctionPolicy; }

    public Boolean getNotifyStudents() { return notifyStudents; }
    public void setNotifyStudents(Boolean notifyStudents) { this.notifyStudents = notifyStudents; }
}
