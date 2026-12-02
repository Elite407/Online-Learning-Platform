package com.olp.dto;

import java.time.LocalDateTime;

/**
 * Step 65 / FR-I51 — Admin-configured platform limits for course gamification rules & challenges.
 */
public class GamificationAdminLimitsDto {

    private Integer maxPointsPerLecture;
    private Integer maxPointsPerQuiz;
    private Integer maxPointsPerExam;
    private Integer maxPointsPerAssignment;
    private Integer maxPointsPerDiscussion;
    private Integer maxPointsPerCourseCompletion;
    private Integer maxPointsPerDailyLogin;
    private Integer maxStreakBonusPoints;
    private Integer minStreakDays;
    private Integer maxStreakDays;
    private Integer maxBadgePointsThreshold;
    private Integer maxChallengePointsReward;
    private Integer maxActiveChallengesPerCourse;
    private String updatedByName;
    private LocalDateTime updatedAt;

    public GamificationAdminLimitsDto() {}

    public Integer getMaxPointsPerLecture() { return maxPointsPerLecture; }
    public void setMaxPointsPerLecture(Integer maxPointsPerLecture) { this.maxPointsPerLecture = maxPointsPerLecture; }

    public Integer getMaxPointsPerQuiz() { return maxPointsPerQuiz; }
    public void setMaxPointsPerQuiz(Integer maxPointsPerQuiz) { this.maxPointsPerQuiz = maxPointsPerQuiz; }

    public Integer getMaxPointsPerExam() { return maxPointsPerExam; }
    public void setMaxPointsPerExam(Integer maxPointsPerExam) { this.maxPointsPerExam = maxPointsPerExam; }

    public Integer getMaxPointsPerAssignment() { return maxPointsPerAssignment; }
    public void setMaxPointsPerAssignment(Integer maxPointsPerAssignment) { this.maxPointsPerAssignment = maxPointsPerAssignment; }

    public Integer getMaxPointsPerDiscussion() { return maxPointsPerDiscussion; }
    public void setMaxPointsPerDiscussion(Integer maxPointsPerDiscussion) { this.maxPointsPerDiscussion = maxPointsPerDiscussion; }

    public Integer getMaxPointsPerCourseCompletion() { return maxPointsPerCourseCompletion; }
    public void setMaxPointsPerCourseCompletion(Integer maxPointsPerCourseCompletion) { this.maxPointsPerCourseCompletion = maxPointsPerCourseCompletion; }

    public Integer getMaxPointsPerDailyLogin() { return maxPointsPerDailyLogin; }
    public void setMaxPointsPerDailyLogin(Integer maxPointsPerDailyLogin) { this.maxPointsPerDailyLogin = maxPointsPerDailyLogin; }

    public Integer getMaxStreakBonusPoints() { return maxStreakBonusPoints; }
    public void setMaxStreakBonusPoints(Integer maxStreakBonusPoints) { this.maxStreakBonusPoints = maxStreakBonusPoints; }

    public Integer getMinStreakDays() { return minStreakDays; }
    public void setMinStreakDays(Integer minStreakDays) { this.minStreakDays = minStreakDays; }

    public Integer getMaxStreakDays() { return maxStreakDays; }
    public void setMaxStreakDays(Integer maxStreakDays) { this.maxStreakDays = maxStreakDays; }

    public Integer getMaxBadgePointsThreshold() { return maxBadgePointsThreshold; }
    public void setMaxBadgePointsThreshold(Integer maxBadgePointsThreshold) { this.maxBadgePointsThreshold = maxBadgePointsThreshold; }

    public Integer getMaxChallengePointsReward() { return maxChallengePointsReward; }
    public void setMaxChallengePointsReward(Integer maxChallengePointsReward) { this.maxChallengePointsReward = maxChallengePointsReward; }

    public Integer getMaxActiveChallengesPerCourse() { return maxActiveChallengesPerCourse; }
    public void setMaxActiveChallengesPerCourse(Integer maxActiveChallengesPerCourse) { this.maxActiveChallengesPerCourse = maxActiveChallengesPerCourse; }

    public String getUpdatedByName() { return updatedByName; }
    public void setUpdatedByName(String updatedByName) { this.updatedByName = updatedByName; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
