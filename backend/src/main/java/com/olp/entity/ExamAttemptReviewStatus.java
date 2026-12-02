package com.olp.entity;

/**
 * Review and escalation status for flagged exam attempts (FR-I69, Step 56).
 */
public enum ExamAttemptReviewStatus {
    NONE,
    PENDING,
    CLEARED,
    ESCALATED,
    /** ADM-043 (FR-A19): Attempt nullified by admin due to confirmed malpractice. */
    INVALIDATED
}
