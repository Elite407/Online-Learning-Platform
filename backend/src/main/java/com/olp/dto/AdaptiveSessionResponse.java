package com.olp.dto;

public class AdaptiveSessionResponse {
    private Integer sessionId;
    private Integer attemptId;
    private Integer courseId;
    private Integer targetLength;
    private Integer questionsServed;
    private String status;

    public Integer getSessionId() { return sessionId; }
    public void setSessionId(Integer sessionId) { this.sessionId = sessionId; }
    public Integer getAttemptId() { return attemptId; }
    public void setAttemptId(Integer attemptId) { this.attemptId = attemptId; }
    public Integer getCourseId() { return courseId; }
    public void setCourseId(Integer courseId) { this.courseId = courseId; }
    public Integer getTargetLength() { return targetLength; }
    public void setTargetLength(Integer targetLength) { this.targetLength = targetLength; }
    public Integer getQuestionsServed() { return questionsServed; }
    public void setQuestionsServed(Integer questionsServed) { this.questionsServed = questionsServed; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
