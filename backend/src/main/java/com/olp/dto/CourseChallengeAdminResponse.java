package com.olp.dto;

import java.time.LocalDateTime;

/**
 * Step 66 / FR-I52 — Instructor view of a course learning challenge with participation counts.
 */
public class CourseChallengeAdminResponse {

    private Integer id;
    private Integer courseId;
    private String courseTitle;
    private String title;
    private String description;
    private String targetType;
    private Integer targetCount;
    private Integer pointsReward;
    private LocalDateTime startDate;
    private LocalDateTime endDate;
    private boolean active;
    private boolean currentlyRunning;
    private long participantsCount;
    private long completedCount;
    private LocalDateTime createdAt;

    public CourseChallengeAdminResponse() {}

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public Integer getCourseId() { return courseId; }
    public void setCourseId(Integer courseId) { this.courseId = courseId; }

    public String getCourseTitle() { return courseTitle; }
    public void setCourseTitle(String courseTitle) { this.courseTitle = courseTitle; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getTargetType() { return targetType; }
    public void setTargetType(String targetType) { this.targetType = targetType; }

    public Integer getTargetCount() { return targetCount; }
    public void setTargetCount(Integer targetCount) { this.targetCount = targetCount; }

    public Integer getPointsReward() { return pointsReward; }
    public void setPointsReward(Integer pointsReward) { this.pointsReward = pointsReward; }

    public LocalDateTime getStartDate() { return startDate; }
    public void setStartDate(LocalDateTime startDate) { this.startDate = startDate; }

    public LocalDateTime getEndDate() { return endDate; }
    public void setEndDate(LocalDateTime endDate) { this.endDate = endDate; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public boolean isCurrentlyRunning() { return currentlyRunning; }
    public void setCurrentlyRunning(boolean currentlyRunning) { this.currentlyRunning = currentlyRunning; }

    public long getParticipantsCount() { return participantsCount; }
    public void setParticipantsCount(long participantsCount) { this.participantsCount = participantsCount; }

    public long getCompletedCount() { return completedCount; }
    public void setCompletedCount(long completedCount) { this.completedCount = completedCount; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
