package com.olp.dto;

import java.time.LocalDateTime;

/**
 * Step 66 / FR-I52 — Student leaderboard privacy alias preference response.
 */
public class LeaderboardAliasResponse {

    private Integer studentId;
    private Integer courseId;
    private boolean useAlias;
    private String aliasName;
    private String effectiveDisplayName;
    private boolean aliasAllowedByCourse;
    private boolean forceAliasByCourse;
    private LocalDateTime updatedAt;

    public LeaderboardAliasResponse() {}

    public Integer getStudentId() { return studentId; }
    public void setStudentId(Integer studentId) { this.studentId = studentId; }

    public Integer getCourseId() { return courseId; }
    public void setCourseId(Integer courseId) { this.courseId = courseId; }

    public boolean isUseAlias() { return useAlias; }
    public void setUseAlias(boolean useAlias) { this.useAlias = useAlias; }

    public String getAliasName() { return aliasName; }
    public void setAliasName(String aliasName) { this.aliasName = aliasName; }

    public String getEffectiveDisplayName() { return effectiveDisplayName; }
    public void setEffectiveDisplayName(String effectiveDisplayName) { this.effectiveDisplayName = effectiveDisplayName; }

    public boolean isAliasAllowedByCourse() { return aliasAllowedByCourse; }
    public void setAliasAllowedByCourse(boolean aliasAllowedByCourse) { this.aliasAllowedByCourse = aliasAllowedByCourse; }

    public boolean isForceAliasByCourse() { return forceAliasByCourse; }
    public void setForceAliasByCourse(boolean forceAliasByCourse) { this.forceAliasByCourse = forceAliasByCourse; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
