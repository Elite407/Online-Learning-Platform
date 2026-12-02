package com.olp.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Step 65 / FR-I51 — Platform-wide admin limits governing per-course gamification rules
 * (max points per activity, streak day bounds, badge thresholds, and challenge reward caps).
 */
@Entity
@Table(name = "gamification_admin_limits")
public class GamificationAdminLimit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "max_points_per_lecture", nullable = false)
    private Integer maxPointsPerLecture = 50;

    @Column(name = "max_points_per_quiz", nullable = false)
    private Integer maxPointsPerQuiz = 100;

    @Column(name = "max_points_per_exam", nullable = false)
    private Integer maxPointsPerExam = 200;

    @Column(name = "max_points_per_assignment", nullable = false)
    private Integer maxPointsPerAssignment = 100;

    @Column(name = "max_points_per_discussion", nullable = false)
    private Integer maxPointsPerDiscussion = 50;

    @Column(name = "max_points_per_course_completion", nullable = false)
    private Integer maxPointsPerCourseCompletion = 500;

    @Column(name = "max_points_per_daily_login", nullable = false)
    private Integer maxPointsPerDailyLogin = 25;

    @Column(name = "max_streak_bonus_points", nullable = false)
    private Integer maxStreakBonusPoints = 100;

    @Column(name = "min_streak_days", nullable = false)
    private Integer minStreakDays = 2;

    @Column(name = "max_streak_days", nullable = false)
    private Integer maxStreakDays = 365;

    @Column(name = "max_badge_points_threshold", nullable = false)
    private Integer maxBadgePointsThreshold = 10000;

    @Column(name = "max_challenge_points_reward", nullable = false)
    private Integer maxChallengePointsReward = 500;

    @Column(name = "max_active_challenges_per_course", nullable = false)
    private Integer maxActiveChallengesPerCourse = 10;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = LocalDateTime.now();
    }

    public GamificationAdminLimit() {}

    public static GamificationAdminLimit defaults() {
        return new GamificationAdminLimit();
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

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

    public User getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(User updatedBy) { this.updatedBy = updatedBy; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
