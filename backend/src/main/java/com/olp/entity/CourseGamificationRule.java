package com.olp.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Step 65 / FR-I51 & Step 66 / FR-I52 — Per-Course Gamification Rules, Badge Criteria,
 * Streak Settings, and Leaderboard / Challenges Toggles consumed by the student engine (FR-S66–S70).
 */
@Entity
@Table(name = "course_gamification_rules")
public class CourseGamificationRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false, unique = true)
    private Course course;

    // FR-I51: Master enable/disable + points per activity
    @Column(name = "gamification_enabled", nullable = false)
    private Boolean gamificationEnabled = Boolean.TRUE;

    @Column(name = "points_lecture_completed", nullable = false)
    private Integer pointsLectureCompleted = 10;

    @Column(name = "points_quiz_passed", nullable = false)
    private Integer pointsQuizPassed = 25;

    @Column(name = "points_exam_passed", nullable = false)
    private Integer pointsExamPassed = 50;

    @Column(name = "points_assignment_submitted", nullable = false)
    private Integer pointsAssignmentSubmitted = 20;

    @Column(name = "points_discussion_post", nullable = false)
    private Integer pointsDiscussionPost = 15;

    @Column(name = "points_course_completed", nullable = false)
    private Integer pointsCourseCompleted = 150;

    @Column(name = "points_daily_login", nullable = false)
    private Integer pointsDailyLogin = 5;

    // FR-I51: Streak rules
    @Column(name = "streak_enabled", nullable = false)
    private Boolean streakEnabled = Boolean.TRUE;

    @Column(name = "streak_milestone_days", nullable = false)
    private Integer streakMilestoneDays = 7;

    @Column(name = "streak_bonus_points", nullable = false)
    private Integer streakBonusPoints = 25;

    // FR-I51: Badge criteria
    @Column(name = "badges_enabled", nullable = false)
    private Boolean badgesEnabled = Boolean.TRUE;

    @Column(name = "quiz_badge_min_passes", nullable = false)
    private Integer quizBadgeMinPasses = 1;

    @Column(name = "badge_points_threshold", nullable = false)
    private Integer badgePointsThreshold = 100;

    @Column(name = "badge_criteria_json", columnDefinition = "TEXT")
    private String badgeCriteriaJson;

    // FR-I52: Leaderboards & Challenges toggles + privacy alias controls
    @Column(name = "leaderboard_enabled", nullable = false)
    private Boolean leaderboardEnabled = Boolean.TRUE;

    @Column(name = "challenges_enabled", nullable = false)
    private Boolean challengesEnabled = Boolean.TRUE;

    @Column(name = "leaderboard_alias_allowed", nullable = false)
    private Boolean leaderboardAliasAllowed = Boolean.TRUE;

    @Column(name = "leaderboard_force_alias", nullable = false)
    private Boolean leaderboardForceAlias = Boolean.FALSE;

    @Column(name = "leaderboard_top_limit", nullable = false)
    private Integer leaderboardTopLimit = 20;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public CourseGamificationRule() {}

    public static CourseGamificationRule defaultsForCourse(Course course) {
        CourseGamificationRule rule = new CourseGamificationRule();
        rule.setCourse(course);
        return rule;
    }

    public int getPointsForActivity(String activityType) {
        if (activityType == null) {
            return safeInt(pointsDailyLogin, 5);
        }
        return switch (activityType.trim().toUpperCase(Locale.ROOT)) {
            case "LECTURE_COMPLETED" -> safeInt(pointsLectureCompleted, 10);
            case "QUIZ_PASSED" -> safeInt(pointsQuizPassed, 25);
            case "EXAM_PASSED" -> safeInt(pointsExamPassed, 50);
            case "ASSIGNMENT_SUBMITTED" -> safeInt(pointsAssignmentSubmitted, 20);
            case "DISCUSSION_POST" -> safeInt(pointsDiscussionPost, 15);
            case "COURSE_COMPLETED" -> safeInt(pointsCourseCompleted, 150);
            case "DAILY_LOGIN" -> safeInt(pointsDailyLogin, 5);
            default -> safeInt(pointsDailyLogin, 5);
        };
    }

    private static int safeInt(Integer v, int fallback) {
        return v == null ? fallback : v;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public Course getCourse() { return course; }
    public void setCourse(Course course) { this.course = course; }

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

    public String getBadgeCriteriaJson() { return badgeCriteriaJson; }
    public void setBadgeCriteriaJson(String badgeCriteriaJson) { this.badgeCriteriaJson = badgeCriteriaJson; }

    public Boolean getLeaderboardEnabled() { return leaderboardEnabled; }
    public void setLeaderboardEnabled(Boolean leaderboardEnabled) { this.leaderboardEnabled = leaderboardEnabled; }

    public Boolean getChallengesEnabled() { return challengesEnabled; }
    public void setChallengesEnabled(Boolean challengesEnabled) { this.challengesEnabled = challengesEnabled; }

    public Boolean getLeaderboardAliasAllowed() { return leaderboardAliasAllowed; }
    public void setLeaderboardAliasAllowed(Boolean leaderboardAliasAllowed) { this.leaderboardAliasAllowed = leaderboardAliasAllowed; }

    public Boolean getLeaderboardForceAlias() { return leaderboardForceAlias; }
    public void setLeaderboardForceAlias(Boolean leaderboardForceAlias) { this.leaderboardForceAlias = leaderboardForceAlias; }

    public Integer getLeaderboardTopLimit() { return leaderboardTopLimit; }
    public void setLeaderboardTopLimit(Integer leaderboardTopLimit) { this.leaderboardTopLimit = leaderboardTopLimit; }

    public User getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(User updatedBy) { this.updatedBy = updatedBy; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
