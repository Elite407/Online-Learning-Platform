package com.olp.dto;

import java.util.List;

public class AdaptiveSessionReportResponse {
    private Integer sessionId;
    private Integer courseId;
    private String status;
    private Integer questionsServed;
    private List<SubtopicMasteryDto> masteryMap;

    public Integer getSessionId() { return sessionId; }
    public void setSessionId(Integer sessionId) { this.sessionId = sessionId; }
    public Integer getCourseId() { return courseId; }
    public void setCourseId(Integer courseId) { this.courseId = courseId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getQuestionsServed() { return questionsServed; }
    public void setQuestionsServed(Integer questionsServed) { this.questionsServed = questionsServed; }
    public List<SubtopicMasteryDto> getMasteryMap() { return masteryMap; }
    public void setMasteryMap(List<SubtopicMasteryDto> masteryMap) { this.masteryMap = masteryMap; }
}
