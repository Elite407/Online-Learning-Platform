package com.olp.dto;

/**
 * Step 66 / FR-I52 — Per-course toggles for leaderboards, learning challenges,
 * and leaderboard privacy alias options.
 */
public class CourseGamificationTogglesRequest {

    private Boolean leaderboardEnabled;
    private Boolean challengesEnabled;
    private Boolean leaderboardAliasAllowed;
    private Boolean leaderboardForceAlias;
    private Integer leaderboardTopLimit;

    public CourseGamificationTogglesRequest() {}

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
}
