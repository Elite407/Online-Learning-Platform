package com.olp.dto;

import java.util.List;

/**
 * ADM-027 (FR-A04): Request payload to assign or revoke admin/sub_admin roles and permission sets.
 */
public class AssignAdminRoleRequest {

    private String role;
    private List<String> permissions;

    public AssignAdminRoleRequest() {}

    public AssignAdminRoleRequest(String role, List<String> permissions) {
        this.role = role;
        this.permissions = permissions;
    }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public List<String> getPermissions() { return permissions; }
    public void setPermissions(List<String> permissions) { this.permissions = permissions; }
}
