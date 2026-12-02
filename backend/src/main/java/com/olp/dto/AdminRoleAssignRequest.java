package com.olp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Set;

public class AdminRoleAssignRequest {

    @NotNull(message = "User ID is required")
    private Integer userId;

    @NotBlank(message = "Admin role is required")
    private String adminRole;

    private Set<String> permissions;

    public AdminRoleAssignRequest() {
    }

    public AdminRoleAssignRequest(Integer userId, String adminRole, Set<String> permissions) {
        this.userId = userId;
        this.adminRole = adminRole;
        this.permissions = permissions;
    }

    public Integer getUserId() { return userId; }
    public void setUserId(Integer userId) { this.userId = userId; }
    public String getAdminRole() { return adminRole; }
    public void setAdminRole(String adminRole) { this.adminRole = adminRole; }
    public Set<String> getPermissions() { return permissions; }
    public void setPermissions(Set<String> permissions) { this.permissions = permissions; }
}