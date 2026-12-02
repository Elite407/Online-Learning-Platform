package com.olp.dto;

import java.util.List;

/**
 * Step 65 / FR-I51 — Instructor rules form payload for per-course gamification configuration.
 * All values are validated against sensible bounds and admin-configured limits.
 */
public class CourseGamificationRulesRequest {

    private Boolean gamificationEnabled;
    private Integer pointsLectureCompleted;
    private Integer pointsQuizPassed;
    private Integer pointsExamPassed;
    private Integer pointsAssignmentSubmitted;
    private Integer pointsDiscussionPost;
    private Integer pointsCourseCompleted;
    private Integer pointsDailyLogin;
    private Boolean streakEnabled;
    private Integer streakMilestoneDays;
    private Integer streakBonusPoints;
    private Boolean badgesEnabled;
    private Integer quizBadgeMinPasses;
    private Integer badgePointsThreshold;
    private List<BadgeCriterionDto> badgeCriteria;

    public CourseGamificationRulesRequest() {}

    public Boolean getGamificationEnabled() { return gamificationEnabled; }
    public void setGamificationEnabled(Boolean gamificationEnabled) { this.gamificationEnabled = gamificationEnabled; }

    public Integer getPointsLectureCompleted() { return pointsLectureCompleted; }
    public void setPointsLectureCompleted(Integer pointsLectureCompleted) { this.pointsLectureCompleted = pointsLectureCompleted; }

    public Integer getPointsQuizPassed() { return pointsQuizPassed; }
    public void setPointsQuizPassed(Integer pointsQuizPassed) { this.pointsQuizPassed = pointsQuizPassed; }

    public Integer getPointsExamPassed() { return pointsExamPassed; }
    public void setPointsExamPassed(Integer pointsExamPassed) { this.pointsExamPassed = pointsExamPassed; }

    public Integer getPointsAssignmentSubmitted() { return pointsAssignmentSubmitted; }
    public void setPointsAssignmentSubmitted(Integer pointsAssignmentSubmitted) { this.pointsAssignmentSubmitted = pointsAssignmentSubmitted; }

    public Integer getPointsDiscussionPost() { return pointsDiscussionPost; }
    public void setPointsDiscussionPost(Integer pointsDiscussionPost) { this.pointsDiscussionPost = pointsDiscussionPost; }

    public Integer getPointsCourseCompleted() { return pointsCourseCompleted; }
    public void setPointsCourseCompleted(Integer pointsCourseCompleted) { this.pointsCourseCompleted = pointsCourseCompleted; }

    public Integer getPointsDailyLogin() { return pointsDailyLogin; }
    public void setPointsDailyLogin(Integer pointsDailyLogin) { this.pointsDailyLogin = pointsDailyLogin; }

    public Boolean getStreakEnabled() { return streakEnabled; }
    public void setStreakEnabled(Boolean streakEnabled) { this.streakEnabled = streakEnabled; }

    public Integer getStreakMilestoneDays() { return streakMilestoneDays; }
    public void setStreakMilestoneDays(Integer streakMilestoneDays) { this.streakMilestoneDays = streakMilestoneDays; }

    public Integer getStreakBonusPoints() { return streakBonusPoints; }
    public void setStreakBonusPoints(Integer streakBonusPoints) { this.streakBonusPoints = streakBonusPoints; }

    public Boolean getBadgesEnabled() { return badgesEnabled; }
    public void setBadgesEnabled(Boolean badgesEnabled) { this.badgesEnabled = badgesEnabled; }

    public Integer getQuizBadgeMinPasses() { return quizBadgeMinPasses; }
    public void setQuizBadgeMinPasses(Integer quizBadgeMinPasses) { this.quizBadgeMinPasses = quizBadgeMinPasses; }

    public Integer getBadgePointsThreshold() { return badgePointsThreshold; }
    public void setBadgePointsThreshold(Integer badgePointsThreshold) { this.badgePointsThreshold = badgePointsThreshold; }

    public List<BadgeCriterionDto> getBadgeCriteria() { return badgeCriteria; }
    public void setBadgeCriteria(List<BadgeCriterionDto> badgeCriteria) { this.badgeCriteria = badgeCriteria; }
}
