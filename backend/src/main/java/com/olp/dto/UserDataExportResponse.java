package com.olp.dto;

import java.time.LocalDateTime;

/**
 * ADM-034 (FR-A30): Privacy data-subject export summary for a user.
 */
public class UserDataExportResponse {

    private Integer userId;
    private String name;
    private String email;
    private String phoneNumber;
    private String role;
    private String accountStatus;
    private boolean deleted;
    private LocalDateTime createdAt;
    private long enrollmentCount;
    private long paymentCount;
    private LocalDateTime exportedAt;

    public UserDataExportResponse() {}

    public UserDataExportResponse(Integer userId, String name, String email, String phoneNumber,
                                  String role, String accountStatus, boolean deleted,
                                  LocalDateTime createdAt, long enrollmentCount, long paymentCount,
                                  LocalDateTime exportedAt) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.role = role;
        this.accountStatus = accountStatus;
        this.deleted = deleted;
        this.createdAt = createdAt;
        this.enrollmentCount = enrollmentCount;
        this.paymentCount = paymentCount;
        this.exportedAt = exportedAt;
    }

    public Integer getUserId() { return userId; }
    public void setUserId(Integer userId) { this.userId = userId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public String getAccountStatus() { return accountStatus; }
    public void setAccountStatus(String accountStatus) { this.accountStatus = accountStatus; }

    public boolean isDeleted() { return deleted; }
    public void setDeleted(boolean deleted) { this.deleted = deleted; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public long getEnrollmentCount() { return enrollmentCount; }
    public void setEnrollmentCount(long enrollmentCount) { this.enrollmentCount = enrollmentCount; }

    public long getPaymentCount() { return paymentCount; }
    public void setPaymentCount(long paymentCount) { this.paymentCount = paymentCount; }

    public LocalDateTime getExportedAt() { return exportedAt; }
    public void setExportedAt(LocalDateTime exportedAt) { this.exportedAt = exportedAt; }
}
