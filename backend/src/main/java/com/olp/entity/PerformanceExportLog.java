package com.olp.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Audit and job-tracking entity for instructor performance report exports (Step 60 / FR-I47).
 */
@Entity
@Table(name = "performance_export_logs")
public class PerformanceExportLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "job_id", nullable = false, unique = true, length = 64)
    private String jobId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requested_by", nullable = false)
    private User requestedBy;

    @Column(name = "format", nullable = false, length = 10)
    private String format; // CSV or PDF

    @Column(name = "assessment_type", nullable = false, length = 20)
    private String assessmentType = "ALL"; // ALL, QUIZ, EXAM

    @Column(name = "assessment_id")
    private Integer assessmentId;

    @Column(name = "start_date")
    private LocalDateTime startDate;

    @Column(name = "end_date")
    private LocalDateTime endDate;

    @Column(name = "published_only", nullable = false)
    private Boolean publishedOnly = true;

    @Column(name = "include_completion_metrics", nullable = false)
    private Boolean includeCompletionMetrics = true;

    @Column(name = "include_missed_topics", nullable = false)
    private Boolean includeMissedTopics = true;

    @Column(name = "execution_mode", nullable = false, length = 10)
    private String executionMode = "SYNC"; // SYNC or ASYNC

    @Column(name = "status", nullable = false, length = 20)
    private String status = "PENDING"; // PENDING, PROCESSING, COMPLETED, FAILED

    @Column(name = "row_count", nullable = false)
    private Integer rowCount = 0;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "storage_key", length = 500)
    private String storageKey;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @Column(name = "sha256_checksum", length = 64)
    private String sha256Checksum;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "downloaded_count", nullable = false)
    private Integer downloadedCount = 0;

    @Column(name = "last_downloaded_at")
    private LocalDateTime lastDownloadedAt;

    public PerformanceExportLog() {
    }

    @PrePersist
    protected void onCreate() {
        if (this.requestedAt == null) {
            this.requestedAt = LocalDateTime.now();
        }
        if (this.assessmentType == null || this.assessmentType.isBlank()) {
            this.assessmentType = "ALL";
        }
        if (this.publishedOnly == null) {
            this.publishedOnly = true;
        }
        if (this.includeCompletionMetrics == null) {
            this.includeCompletionMetrics = true;
        }
        if (this.includeMissedTopics == null) {
            this.includeMissedTopics = true;
        }
        if (this.executionMode == null || this.executionMode.isBlank()) {
            this.executionMode = "SYNC";
        }
        if (this.status == null || this.status.isBlank()) {
            this.status = "PENDING";
        }
        if (this.rowCount == null) {
            this.rowCount = 0;
        }
        if (this.downloadedCount == null) {
            this.downloadedCount = 0;
        }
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

    public Course getCourse() {
        return course;
    }

    public void setCourse(Course course) {
        this.course = course;
    }

    public User getRequestedBy() {
        return requestedBy;
    }

    public void setRequestedBy(User requestedBy) {
        this.requestedBy = requestedBy;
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

    public Boolean getPublishedOnly() {
        return publishedOnly;
    }

    public void setPublishedOnly(Boolean publishedOnly) {
        this.publishedOnly = publishedOnly;
    }

    public Boolean getIncludeCompletionMetrics() {
        return includeCompletionMetrics;
    }

    public void setIncludeCompletionMetrics(Boolean includeCompletionMetrics) {
        this.includeCompletionMetrics = includeCompletionMetrics;
    }

    public Boolean getIncludeMissedTopics() {
        return includeMissedTopics;
    }

    public void setIncludeMissedTopics(Boolean includeMissedTopics) {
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

    public Integer getRowCount() {
        return rowCount;
    }

    public void setRowCount(Integer rowCount) {
        this.rowCount = rowCount;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public void setStorageKey(String storageKey) {
        this.storageKey = storageKey;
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

    public Integer getDownloadedCount() {
        return downloadedCount;
    }

    public void setDownloadedCount(Integer downloadedCount) {
        this.downloadedCount = downloadedCount;
    }

    public LocalDateTime getLastDownloadedAt() {
        return lastDownloadedAt;
    }

    public void setLastDownloadedAt(LocalDateTime lastDownloadedAt) {
        this.lastDownloadedAt = lastDownloadedAt;
    }
}
