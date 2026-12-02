package com.olp.dto;

/**
 * Step 66 / FR-I52 — Instructor simple challenge configuration (name, goal, reward, dates).
 */
public class CourseChallengeRequest {

    private String title;
    private String description;
    private String targetType; // COMPLETE_LESSONS, PASS_QUIZZES, PASS_EXAMS, SUBMIT_ASSIGNMENTS, DISCUSSION_POSTS, EARN_POINTS, STREAK_DAYS
    private Integer targetCount;
    private Integer pointsReward;
    private String startDate; // ISO date (YYYY-MM-DD) or ISO datetime
    private String endDate;   // ISO date (YYYY-MM-DD) or ISO datetime
    private Boolean isActive;

    public CourseChallengeRequest() {}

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

    public String getStartDate() { return startDate; }
    public void setStartDate(String startDate) { this.startDate = startDate; }

    public String getEndDate() { return endDate; }
    public void setEndDate(String endDate) { this.endDate = endDate; }

    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }
}
