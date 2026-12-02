package com.olp.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Step 65 / FR-I51 & Step 66 / FR-I52 — Complete per-course gamification configuration response
 * including points, streaks, badge criteria, leaderboard/challenge toggles, and active admin limits.
 */
public class CourseGamificationRulesResponse {

    private Integer courseId;
    private String courseTitle;
    private boolean customConfigured;

    // FR-I51 Rules
    private boolean gamificationEnabled;
    private Integer pointsLectureCompleted;
    private Integer pointsQuizPassed;
    private Integer pointsExamPassed;
    private Integer pointsAssignmentSubmitted;
    private Integer pointsDiscussionPost;
    private Integer pointsCourseCompleted;
    private Integer pointsDailyLogin;
    private boolean streakEnabled;
    private Integer streakMilestoneDays;
    private Integer streakBonusPoints;
    private boolean badgesEnabled;
    private Integer quizBadgeMinPasses;
    private Integer badgePointsThreshold;
    private List<BadgeCriterionDto> badgeCriteria;

    // FR-I52 Toggles & Privacy
    private boolean leaderboardEnabled;
    private boolean challengesEnabled;
    private boolean leaderboardAliasAllowed;
    private boolean leaderboardForceAlias;
    private Integer leaderboardTopLimit;

    // Admin Guardrails & Audit
    private GamificationAdminLimitsDto adminLimits;
    private String updatedByName;
    private LocalDateTime updatedAt;

    public CourseGamificationRulesResponse() {}

    public Integer getCourseId() { return courseId; }
    public void setCourseId(Integer courseId) { this.courseId = courseId; }

    public String getCourseTitle() { return courseTitle; }
    public void setCourseTitle(String courseTitle) { this.courseTitle = courseTitle; }

    public boolean isCustomConfigured() { return customConfigured; }
    public void setCustomConfigured(boolean customConfigured) { this.customConfigured = customConfigured; }

    public boolean isGamificationEnabled() { return gamificationEnabled; }
    public void setGamificationEnabled(boolean gamificationEnabled) { this.gamificationEnabled = gamificationEnabled; }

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

    public boolean isStreakEnabled() { return streakEnabled; }
    public void setStreakEnabled(boolean streakEnabled) { this.streakEnabled = streakEnabled; }

    public Integer getStreakMilestoneDays() { return streakMilestoneDays; }
    public void setStreakMilestoneDays(Integer streakMilestoneDays) { this.streakMilestoneDays = streakMilestoneDays; }

    public Integer getStreakBonusPoints() { return streakBonusPoints; }
    public void setStreakBonusPoints(Integer streakBonusPoints) { this.streakBonusPoints = streakBonusPoints; }

    public boolean isBadgesEnabled() { return badgesEnabled; }
    public void setBadgesEnabled(boolean badgesEnabled) { this.badgesEnabled = badgesEnabled; }

    public Integer getQuizBadgeMinPasses() { return quizBadgeMinPasses; }
    public void setQuizBadgeMinPasses(Integer quizBadgeMinPasses) { this.quizBadgeMinPasses = quizBadgeMinPasses; }

    public Integer getBadgePointsThreshold() { return badgePointsThreshold; }
    public void setBadgePointsThreshold(Integer badgePointsThreshold) { this.badgePointsThreshold = badgePointsThreshold; }

    public List<BadgeCriterionDto> getBadgeCriteria() { return badgeCriteria; }
    public void setBadgeCriteria(List<BadgeCriterionDto> badgeCriteria) { this.badgeCriteria = badgeCriteria; }

    public boolean isLeaderboardEnabled() { return leaderboardEnabled; }
    public void setLeaderboardEnabled(boolean leaderboardEnabled) { this.leaderboardEnabled = leaderboardEnabled; }

    public boolean isChallengesEnabled() { return challengesEnabled; }
    public void setChallengesEnabled(boolean challengesEnabled) { this.challengesEnabled = challengesEnabled; }

    public boolean isLeaderboardAliasAllowed() { return leaderboardAliasAllowed; }
    public void setLeaderboardAliasAllowed(boolean leaderboardAliasAllowed) { this.leaderboardAliasAllowed = leaderboardAliasAllowed; }

    public boolean isLeaderboardForceAlias() { return leaderboardForceAlias; }
    public void setLeaderboardForceAlias(boolean leaderboardForceAlias) { this.leaderboardForceAlias = leaderboardForceAlias; }

    public Integer getLeaderboardTopLimit() { return leaderboardTopLimit; }
    public void setLeaderboardTopLimit(Integer leaderboardTopLimit) { this.leaderboardTopLimit = leaderboardTopLimit; }

    public GamificationAdminLimitsDto getAdminLimits() { return adminLimits; }
    public void setAdminLimits(GamificationAdminLimitsDto adminLimits) { this.adminLimits = adminLimits; }

    public String getUpdatedByName() { return updatedByName; }
    public void setUpdatedByName(String updatedByName) { this.updatedByName = updatedByName; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
