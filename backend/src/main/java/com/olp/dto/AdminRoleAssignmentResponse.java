package com.olp.dto;

import java.time.LocalDateTime;
import java.util.Set;

public class AdminRoleAssignmentResponse {

    private Integer id;
    private Integer userId;
    private String name;
    private String email;
    private String userRole;
    private String adminRole;
    private Set<String> permissions;
    private boolean active;
    private LocalDateTime updatedAt;

    public AdminRoleAssignmentResponse() {
    }

    public AdminRoleAssignmentResponse(
            Integer id,
            Integer userId,
            String name,
            String email,
            String userRole,
            String adminRole,
            Set<String> permissions,
            boolean active,
            LocalDateTime updatedAt) {
        this.id = id;
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.userRole = userRole;
        this.adminRole = adminRole;
        this.permissions = permissions;
        this.active = active;
        this.updatedAt = updatedAt;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public Integer getUserId() { return userId; }
    public void setUserId(Integer userId) { this.userId = userId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getUserRole() { return userRole; }
    public void setUserRole(String userRole) { this.userRole = userRole; }
    public String getAdminRole() { return adminRole; }
    public void setAdminRole(String adminRole) { this.adminRole = adminRole; }
    public Set<String> getPermissions() { return permissions; }
    public void setPermissions(Set<String> permissions) { this.permissions = permissions; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}