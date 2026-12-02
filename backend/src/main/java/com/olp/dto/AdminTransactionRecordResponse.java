package com.olp.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * ADM-044 (FR-A23): Unified transaction record spanning payments, refunds, and instructor payouts.
 */
public class AdminTransactionRecordResponse {

    private String recordType; // PAYMENT, REFUND, PAYOUT
    private Integer recordId;
    private String referenceId;
    private Integer userId;
    private String userName;
    private String userEmail;
    private Integer courseId;
    private String courseTitle;
    private BigDecimal amount;
    private String currency;
    private String status;
    private String notes;
    private LocalDateTime createdAt;

    public AdminTransactionRecordResponse() {}

    public AdminTransactionRecordResponse(String recordType, Integer recordId, String referenceId,
                                          Integer userId, String userName, String userEmail,
                                          Integer courseId, String courseTitle, BigDecimal amount,
                                          String currency, String status, String notes,
                                          LocalDateTime createdAt) {
        this.recordType = recordType;
        this.recordId = recordId;
        this.referenceId = referenceId;
        this.userId = userId;
        this.userName = userName;
        this.userEmail = userEmail;
        this.courseId = courseId;
        this.courseTitle = courseTitle;
        this.amount = amount;
        this.currency = currency;
        this.status = status;
        this.notes = notes;
        this.createdAt = createdAt;
    }

    public String getRecordType() { return recordType; }
    public void setRecordType(String recordType) { this.recordType = recordType; }

    public Integer getRecordId() { return recordId; }
    public void setRecordId(Integer recordId) { this.recordId = recordId; }

    public String getReferenceId() { return referenceId; }
    public void setReferenceId(String referenceId) { this.referenceId = referenceId; }

    public Integer getUserId() { return userId; }
    public void setUserId(Integer userId) { this.userId = userId; }

    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }

    public String getUserEmail() { return userEmail; }
    public void setUserEmail(String userEmail) { this.userEmail = userEmail; }

    public Integer getCourseId() { return courseId; }
    public void setCourseId(Integer courseId) { this.courseId = courseId; }

    public String getCourseTitle() { return courseTitle; }
    public void setCourseTitle(String courseTitle) { this.courseTitle = courseTitle; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
