package com.olp.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Response envelope for FR-I53 AI quiz question suggestions.
 * Always returns unsaved DRAFT items labeled "AI-generated".
 */
public class AiQuestionSuggestionResponse {

    private String sessionId;
    private Integer courseId;
    private Integer lessonId;
    private Integer lectureId;
    private String sourceTitle;
    private String label = "AI-generated";
    private String mode;
    private boolean degraded;
    private String notice;
    private LocalDateTime generatedAt;
    private List<AiQuestionDraftDto> drafts = new ArrayList<>();

    public AiQuestionSuggestionResponse() {
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public Integer getCourseId() {
        return courseId;
    }

    public void setCourseId(Integer courseId) {
        this.courseId = courseId;
    }

    public Integer getLessonId() {
        return lessonId;
    }

    public void setLessonId(Integer lessonId) {
        this.lessonId = lessonId;
    }

    public Integer getLectureId() {
        return lectureId;
    }

    public void setLectureId(Integer lectureId) {
        this.lectureId = lectureId;
    }

    public String getSourceTitle() {
        return sourceTitle;
    }

    public void setSourceTitle(String sourceTitle) {
        this.sourceTitle = sourceTitle;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public boolean isDegraded() {
        return degraded;
    }

    public void setDegraded(boolean degraded) {
        this.degraded = degraded;
    }

    public String getNotice() {
        return notice;
    }

    public void setNotice(String notice) {
        this.notice = notice;
    }

    public LocalDateTime getGeneratedAt() {
        return generatedAt;
    }

    public void setGeneratedAt(LocalDateTime generatedAt) {
        this.generatedAt = generatedAt;
    }

    public List<AiQuestionDraftDto> getDrafts() {
        return drafts;
    }

    public void setDrafts(List<AiQuestionDraftDto> drafts) {
        this.drafts = drafts != null ? drafts : new ArrayList<>();
    }
}
