package com.olp.dto;

/**
 * Step 66 / FR-I52 — Student leaderboard privacy alias preference request.
 */
public class LeaderboardAliasRequest {

    private Integer courseId; // Optional: null updates global default alias, non-null updates course-specific alias
    private boolean useAlias;
    private String aliasName;

    public LeaderboardAliasRequest() {}

    public Integer getCourseId() { return courseId; }
    public void setCourseId(Integer courseId) { this.courseId = courseId; }

    public boolean isUseAlias() { return useAlias; }
    public void setUseAlias(boolean useAlias) { this.useAlias = useAlias; }

    public String getAliasName() { return aliasName; }
    public void setAliasName(String aliasName) { this.aliasName = aliasName; }
}
