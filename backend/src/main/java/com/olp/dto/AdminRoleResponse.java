package com.olp.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * ADM-027 (FR-A04): Response DTO representing an admin or sub_admin user and their permission set.
 */
public class AdminRoleResponse {

    private Integer userId;
    private String name;
    private String email;
    private String role;
    private String accountStatus;
    private List<String> permissions;
    private LocalDateTime updatedAt;

    public AdminRoleResponse() {}

    public AdminRoleResponse(Integer userId, String name, String email, String role,
                             String accountStatus, List<String> permissions, LocalDateTime updatedAt) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.role = role;
        this.accountStatus = accountStatus;
        this.permissions = permissions;
        this.updatedAt = updatedAt;
    }

    public Integer getUserId() { return userId; }
    public void setUserId(Integer userId) { this.userId = userId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public String getAccountStatus() { return accountStatus; }
    public void setAccountStatus(String accountStatus) { this.accountStatus = accountStatus; }

    public List<String> getPermissions() { return permissions; }
    public void setPermissions(List<String> permissions) { this.permissions = permissions; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
