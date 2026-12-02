package com.olp.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class RagAskResponse {

    private Integer queryId;
    private Integer courseId;
    private String question;
    private String answer;
    private String contextTitle;
    private List<CitationDto> citations = new ArrayList<>();
    private Integer pdfCharactersExtracted = 0;
    private String mode;
    private List<String> suggestedFollowUps = new ArrayList<>();
    private LocalDateTime createdAt;

    public RagAskResponse() {}

    public static class CitationDto {
        private String lectureTitle;
        private String timestamp;
        private Integer startSeconds;
        private String excerpt;

        public CitationDto() {}

        public CitationDto(String lectureTitle, String timestamp, Integer startSeconds, String excerpt) {
            this.lectureTitle = lectureTitle;
            this.timestamp = timestamp;
            this.startSeconds = startSeconds;
            this.excerpt = excerpt;
        }

        public String getLectureTitle() { return lectureTitle; }
        public void setLectureTitle(String lectureTitle) { this.lectureTitle = lectureTitle; }
        public String getTimestamp() { return timestamp; }
        public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
        public Integer getStartSeconds() { return startSeconds; }
        public void setStartSeconds(Integer startSeconds) { this.startSeconds = startSeconds; }
        public String getExcerpt() { return excerpt; }
        public void setExcerpt(String excerpt) { this.excerpt = excerpt; }
    }

    public Integer getQueryId() { return queryId; }
    public void setQueryId(Integer queryId) { this.queryId = queryId; }
    public Integer getCourseId() { return courseId; }
    public void setCourseId(Integer courseId) { this.courseId = courseId; }
    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }
    public String getAnswer() { return answer; }
    public void setAnswer(String answer) { this.answer = answer; }
    public String getContextTitle() { return contextTitle; }
    public void setContextTitle(String contextTitle) { this.contextTitle = contextTitle; }
    public List<CitationDto> getCitations() { return citations; }
    public void setCitations(List<CitationDto> citations) { this.citations = citations; }
    public Integer getPdfCharactersExtracted() { return pdfCharactersExtracted; }
    public void setPdfCharactersExtracted(Integer pdfCharactersExtracted) { this.pdfCharactersExtracted = pdfCharactersExtracted; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public List<String> getSuggestedFollowUps() { return suggestedFollowUps; }
    public void setSuggestedFollowUps(List<String> suggestedFollowUps) { this.suggestedFollowUps = suggestedFollowUps; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}