package com.olp.entity;

/**
 * ADM-027 (FR-A04): Granular administrative permissions assignable to admin/sub-admin accounts.
 * Full 'admin' accounts implicitly possess all permissions.
 */
public enum AdminPermission {
    USER_MANAGEMENT,
    INSTRUCTOR_APPROVAL,
    COURSE_MODERATION,
    ANALYTICS_VIEW,
    AUDIT_VIEW,
    ROLE_MANAGEMENT,
    MANAGE_USERS,
    APPROVE_INSTRUCTORS,
    MANAGE_COURSES,
    MODERATE_CONTENT,
    REVIEW_QUESTION_REPORTS,
    OVERSEE_EXAMS,
    MANAGE_FINANCE,
    VIEW_ANALYTICS,
    EXPORT_REPORTS,
    MANAGE_ANNOUNCEMENTS,
    MANAGE_TEMPLATES,
    MANAGE_SETTINGS,
    MANAGE_INTEGRATIONS,
    MANAGE_COMPLIANCE,
    VIEW_AUDIT_LOGS,
    MANAGE_ADMIN_ROLES;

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
