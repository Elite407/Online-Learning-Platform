package com.olp.dto;

import java.time.LocalDateTime;

public class ContentReportResponse {
    private Integer id;
    private String targetType;
    private Integer targetId;
    private String contentPreview;
    private Integer authorId;
    private String authorName;
    private Integer reporterId;
    private String reason;
    private String severity;
    private int severityRank;
    private String status;
    private String moderatorNotes;
    private LocalDateTime resolvedAt;
    private LocalDateTime createdAt;

    public ContentReportResponse() {}

    public ContentReportResponse(Integer id, String targetType, Integer targetId, String contentPreview,
                                 Integer authorId, String authorName, Integer reporterId, String reason,
                                 String severity, int severityRank, String status, String moderatorNotes,
                                 LocalDateTime resolvedAt, LocalDateTime createdAt) {
        this.id = id;
        this.targetType = targetType;
        this.targetId = targetId;
        this.contentPreview = contentPreview;
        this.authorId = authorId;
        this.authorName = authorName;
        this.reporterId = reporterId;
        this.reason = reason;
        this.severity = severity;
        this.severityRank = severityRank;
        this.status = status;
        this.moderatorNotes = moderatorNotes;
        this.resolvedAt = resolvedAt;
        this.createdAt = createdAt;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public String getTargetType() { return targetType; }
    public void setTargetType(String targetType) { this.targetType = targetType; }

    public Integer getTargetId() { return targetId; }
    public void setTargetId(Integer targetId) { this.targetId = targetId; }

    public String getContentPreview() { return contentPreview; }
    public void setContentPreview(String contentPreview) { this.contentPreview = contentPreview; }

    public Integer getAuthorId() { return authorId; }
    public void setAuthorId(Integer authorId) { this.authorId = authorId; }

    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }

    public Integer getReporterId() { return reporterId; }
    public void setReporterId(Integer reporterId) { this.reporterId = reporterId; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }

    public int getSeverityRank() { return severityRank; }
    public void setSeverityRank(int severityRank) { this.severityRank = severityRank; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getModeratorNotes() { return moderatorNotes; }
    public void setModeratorNotes(String moderatorNotes) { this.moderatorNotes = moderatorNotes; }

    public LocalDateTime getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(LocalDateTime resolvedAt) { this.resolvedAt = resolvedAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
