package com.olp.dto;

import java.time.LocalDateTime;

/**
 * ADM-041 (FR-A17): Platform-wide exam schedule summary for administrative oversight.
 */
public class AdminExamScheduleResponse {
    private Integer examId;
    private String title;
    private Integer courseId;
    private String courseTitle;
    private LocalDateTime startWindow;
    private LocalDateTime endWindow;
    private Integer durationMinutes;
    private String timeZone;
    private String status;
    private long attemptCount;

    public AdminExamScheduleResponse() {}

    public AdminExamScheduleResponse(Integer examId, String title, Integer courseId, String courseTitle,
                                     LocalDateTime startWindow, LocalDateTime endWindow, Integer durationMinutes,
                                     String timeZone, String status, long attemptCount) {
        this.examId = examId;
        this.title = title;
        this.courseId = courseId;
        this.courseTitle = courseTitle;
        this.startWindow = startWindow;
        this.endWindow = endWindow;
        this.durationMinutes = durationMinutes;
        this.timeZone = timeZone;
        this.status = status;
        this.attemptCount = attemptCount;
    }

    public Integer getExamId() { return examId; }
    public void setExamId(Integer examId) { this.examId = examId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public Integer getCourseId() { return courseId; }
    public void setCourseId(Integer courseId) { this.courseId = courseId; }

    public String getCourseTitle() { return courseTitle; }
    public void setCourseTitle(String courseTitle) { this.courseTitle = courseTitle; }

    public LocalDateTime getStartWindow() { return startWindow; }
    public void setStartWindow(LocalDateTime startWindow) { this.startWindow = startWindow; }

    public LocalDateTime getEndWindow() { return endWindow; }
    public void setEndWindow(LocalDateTime endWindow) { this.endWindow = endWindow; }

    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }

    public String getTimeZone() { return timeZone; }
    public void setTimeZone(String timeZone) { this.timeZone = timeZone; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public long getAttemptCount() { return attemptCount; }
    public void setAttemptCount(long attemptCount) { this.attemptCount = attemptCount; }
}
