package com.olp.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Request DTO for FR-I53 AI Quiz Question Suggestions.
 * Instructors may supply a lessonId, lectureId, optional transcriptText/notesText, count, and FR-I21 question types.
 */
public class AiQuestionSuggestionRequest {

    private Integer courseId;
    private Integer lessonId;
    private Integer lectureId;
    private String transcriptText;
    private String notesText;
    private Integer count = 5;
    private List<String> questionTypes = new ArrayList<>();
    private String difficulty = "MEDIUM";
    private String topic;

    public AiQuestionSuggestionRequest() {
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

    public String getTranscriptText() {
        return transcriptText;
    }

    public void setTranscriptText(String transcriptText) {
        this.transcriptText = transcriptText;
    }

    public String getNotesText() {
        return notesText;
    }

    public void setNotesText(String notesText) {
        this.notesText = notesText;
    }

    public Integer getCount() {
        return count;
    }

    public void setCount(Integer count) {
        this.count = count;
    }

    public List<String> getQuestionTypes() {
        return questionTypes;
    }

    public void setQuestionTypes(List<String> questionTypes) {
        this.questionTypes = questionTypes != null ? questionTypes : new ArrayList<>();
    }

    public String getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(String difficulty) {
        this.difficulty = difficulty;
    }

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }
}
