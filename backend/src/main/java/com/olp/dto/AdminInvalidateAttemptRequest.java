package com.olp.dto;

/**
 * ADM-043 (FR-A19): Request payload to invalidate/nullify an exam attempt for confirmed malpractice.
 */
public class AdminInvalidateAttemptRequest {
    private String reason;
    private String notes;

    public AdminInvalidateAttemptRequest() {}

    public AdminInvalidateAttemptRequest(String reason, String notes) {
        this.reason = reason;
        this.notes = notes;
    }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
