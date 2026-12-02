package com.olp.dto;

import com.olp.entity.PerformanceExportLog;

import java.time.LocalDateTime;

/**
 * Response DTO describing a performance export job and audit log record (Step 60 / FR-I47).
 */
public class PerformanceExportJobResponse {

    private Integer id;
    private String jobId;
    private Integer courseId;
    private String courseTitle;
    private Integer requestedById;
    private String requestedByName;
    private String format;
    private String assessmentType;
    private Integer assessmentId;
    private LocalDateTime startDate;
    private LocalDateTime endDate;
    private boolean publishedOnly;
    private boolean includeCompletionMetrics;
    private boolean includeMissedTopics;
    private String executionMode; // SYNC or ASYNC
    private String status;        // PENDING, PROCESSING, COMPLETED, FAILED
    private int rowCount;
    private String fileName;
    private Long fileSizeBytes;
    private String sha256Checksum;
    private String errorMessage;
    private LocalDateTime requestedAt;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    private int downloadedCount;
    private LocalDateTime lastDownloadedAt;
    private String statusUrl;
    private String downloadUrl;

    public PerformanceExportJobResponse() {
    }

    public static PerformanceExportJobResponse fromEntity(PerformanceExportLog log) {
        if (log == null) {
            return null;
        }
        PerformanceExportJobResponse dto = new PerformanceExportJobResponse();
        dto.setId(log.getId());
        dto.setJobId(log.getJobId());
        if (log.getCourse() != null) {
            dto.setCourseId(log.getCourse().getId());
            dto.setCourseTitle(log.getCourse().getTitle());
        }
        if (log.getRequestedBy() != null) {
            dto.setRequestedById(log.getRequestedBy().getId());
            dto.setRequestedByName(log.getRequestedBy().getName());
        }
        dto.setFormat(log.getFormat());
        dto.setAssessmentType(log.getAssessmentType());
        dto.setAssessmentId(log.getAssessmentId());
        dto.setStartDate(log.getStartDate());
        dto.setEndDate(log.getEndDate());
        dto.setPublishedOnly(Boolean.TRUE.equals(log.getPublishedOnly()));
        dto.setIncludeCompletionMetrics(Boolean.TRUE.equals(log.getIncludeCompletionMetrics()));
        dto.setIncludeMissedTopics(Boolean.TRUE.equals(log.getIncludeMissedTopics()));
        dto.setExecutionMode(log.getExecutionMode());
        dto.setStatus(log.getStatus());
        dto.setRowCount(log.getRowCount() != null ? log.getRowCount() : 0);
        dto.setFileName(log.getFileName());
        dto.setFileSizeBytes(log.getFileSizeBytes());
        dto.setSha256Checksum(log.getSha256Checksum());
        dto.setErrorMessage(log.getErrorMessage());
        dto.setRequestedAt(log.getRequestedAt());
        dto.setStartedAt(log.getStartedAt());
        dto.setCompletedAt(log.getCompletedAt());
        dto.setDownloadedCount(log.getDownloadedCount() != null ? log.getDownloadedCount() : 0);
        dto.setLastDownloadedAt(log.getLastDownloadedAt());
        dto.setStatusUrl("/api/instructor/analytics/exports/" + log.getJobId());
        if ("COMPLETED".equalsIgnoreCase(log.getStatus())) {
            dto.setDownloadUrl("/api/instructor/analytics/exports/" + log.getJobId() + "/download");
        }
        return dto;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getJobId() {
        return jobId;
    }

    public void setJobId(String jobId) {
        this.jobId = jobId;
    }

    public Integer getCourseId() {
        return courseId;
    }

    public void setCourseId(Integer courseId) {
        this.courseId = courseId;
    }

    public String getCourseTitle() {
        return courseTitle;
    }

    public void setCourseTitle(String courseTitle) {
        this.courseTitle = courseTitle;
    }

    public Integer getRequestedById() {
        return requestedById;
    }

    public void setRequestedById(Integer requestedById) {
        this.requestedById = requestedById;
    }

    public String getRequestedByName() {
        return requestedByName;
    }

    public void setRequestedByName(String requestedByName) {
        this.requestedByName = requestedByName;
    }

    public String getFormat() {
        return format;
    }

    public void setFormat(String format) {
        this.format = format;
    }

    public String getAssessmentType() {
        return assessmentType;
    }

    public void setAssessmentType(String assessmentType) {
        this.assessmentType = assessmentType;
    }

    public Integer getAssessmentId() {
        return assessmentId;
    }

    public void setAssessmentId(Integer assessmentId) {
        this.assessmentId = assessmentId;
    }

    public LocalDateTime getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDateTime startDate) {
        this.startDate = startDate;
    }

    public LocalDateTime getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDateTime endDate) {
        this.endDate = endDate;
    }

    public boolean isPublishedOnly() {
        return publishedOnly;
    }

    public void setPublishedOnly(boolean publishedOnly) {
        this.publishedOnly = publishedOnly;
    }

    public boolean isIncludeCompletionMetrics() {
        return includeCompletionMetrics;
    }

    public void setIncludeCompletionMetrics(boolean includeCompletionMetrics) {
        this.includeCompletionMetrics = includeCompletionMetrics;
    }

    public boolean isIncludeMissedTopics() {
        return includeMissedTopics;
    }

    public void setIncludeMissedTopics(boolean includeMissedTopics) {
        this.includeMissedTopics = includeMissedTopics;
    }

    public String getExecutionMode() {
        return executionMode;
    }

    public void setExecutionMode(String executionMode) {
        this.executionMode = executionMode;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getRowCount() {
        return rowCount;
    }

    public void setRowCount(int rowCount) {
        this.rowCount = rowCount;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public Long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void setFileSizeBytes(Long fileSizeBytes) {
        this.fileSizeBytes = fileSizeBytes;
    }

    public String getSha256Checksum() {
        return sha256Checksum;
    }

    public void setSha256Checksum(String sha256Checksum) {
        this.sha256Checksum = sha256Checksum;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public LocalDateTime getRequestedAt() {
        return requestedAt;
    }

    public void setRequestedAt(LocalDateTime requestedAt) {
        this.requestedAt = requestedAt;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public int getDownloadedCount() {
        return downloadedCount;
    }

    public void setDownloadedCount(int downloadedCount) {
        this.downloadedCount = downloadedCount;
    }

    public LocalDateTime getLastDownloadedAt() {
        return lastDownloadedAt;
    }

    public void setLastDownloadedAt(LocalDateTime lastDownloadedAt) {
        this.lastDownloadedAt = lastDownloadedAt;
    }

    public String getStatusUrl() {
        return statusUrl;
    }

    public void setStatusUrl(String statusUrl) {
        this.statusUrl = statusUrl;
    }

    public String getDownloadUrl() {
        return downloadUrl;
    }

    public void setDownloadUrl(String downloadUrl) {
        this.downloadUrl = downloadUrl;
    }
}
