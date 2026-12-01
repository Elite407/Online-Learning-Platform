package com.olp.entity;

/**
 * Granular permissions for admin and sub-admin roles (FR-A04, ADM-027).
 */
public enum AdminPermission {
    USER_MANAGEMENT,
    INSTRUCTOR_APPROVAL,
    COURSE_MODERATION,
    ANALYTICS_VIEW,
    AUDIT_VIEW,
    ROLE_MANAGEMENT;

    public static AdminPermission fromString(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Permission cannot be blank");
        }
        String normalized = value.trim().toUpperCase().replace("-", "_").replace(" ", "_");
        for (AdminPermission perm : values()) {
            if (perm.name().equalsIgnoreCase(normalized)) {
                return perm;
            }
        }
        throw new IllegalArgumentException("Invalid admin permission: " + value);
    }
}