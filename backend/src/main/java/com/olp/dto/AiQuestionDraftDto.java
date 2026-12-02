package com.olp.dto;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Unsaved AI-generated question draft returned by FR-I53 and reviewed through FR-I55.
 * Never persisted to student-facing tables until explicitly accepted by an instructor.
 */
public class AiQuestionDraftDto {

    private String draftId;
    private Integer courseId;
    private Integer lessonId;
    private Integer lectureId;
    private String questionText;
    private String questionType;
    private List<String> options = new ArrayList<>();
    private String correctAnswer;
    private BigDecimal numericalTolerance;
    private String gradingRubric;
    private String explanation;
    private String difficulty = "MEDIUM";
    private String topic;
    private BigDecimal defaultMarks = BigDecimal.ONE;
    private BigDecimal negativeMarks = BigDecimal.ZERO;
    private String origin = "AI_GENERATED";
    private String reviewStatus = "DRAFT";
    private String reviewerNotes;
    private Integer savedQuestionId;
    private Integer savedQuizQuestionId;

    public AiQuestionDraftDto() {
    }

    public String getDraftId() {
        return draftId;
    }

    public void setDraftId(String draftId) {
        this.draftId = draftId;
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

    public List<String> getOptions() {
        return options;
    }

    public void setOptions(List<String> options) {
        this.options = options != null ? new ArrayList<>(options) : new ArrayList<>();
    }

    public String getCorrectAnswer() {
        return correctAnswer;
    }

    public void setCorrectAnswer(String correctAnswer) {
        this.correctAnswer = correctAnswer;
    }

    public BigDecimal getNumericalTolerance() {
        return numericalTolerance;
    }

    public void setNumericalTolerance(BigDecimal numericalTolerance) {
        this.numericalTolerance = numericalTolerance;
    }

    public String getGradingRubric() {
        return gradingRubric;
    }

    public void setGradingRubric(String gradingRubric) {
        this.gradingRubric = gradingRubric;
    }

    public String getExplanation() {
        return explanation;
    }

    public void setExplanation(String explanation) {
        this.explanation = explanation;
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

    public BigDecimal getDefaultMarks() {
        return defaultMarks;
    }

    public void setDefaultMarks(BigDecimal defaultMarks) {
        this.defaultMarks = defaultMarks;
    }

    public BigDecimal getNegativeMarks() {
        return negativeMarks;
    }

    public void setNegativeMarks(BigDecimal negativeMarks) {
        this.negativeMarks = negativeMarks;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }

    public String getReviewStatus() {
        return reviewStatus;
    }

    public void setReviewStatus(String reviewStatus) {
        this.reviewStatus = reviewStatus;
    }

    public String getReviewerNotes() {
        return reviewerNotes;
    }

    public void setReviewerNotes(String reviewerNotes) {
        this.reviewerNotes = reviewerNotes;
    }

    public Integer getSavedQuestionId() {
        return savedQuestionId;
    }

    public void setSavedQuestionId(Integer savedQuestionId) {
        this.savedQuestionId = savedQuestionId;
    }

    public Integer getSavedQuizQuestionId() {
        return savedQuizQuestionId;
    }

    public void setSavedQuizQuestionId(Integer savedQuizQuestionId) {
        this.savedQuizQuestionId = savedQuizQuestionId;
    }
}
