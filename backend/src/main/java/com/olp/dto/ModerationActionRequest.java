package com.olp.dto;

public class ModerationActionRequest {
    private String action;
    private String reason;
    private String editedTitle;
    private String editedContent;

    public ModerationActionRequest() {}

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getEditedTitle() { return editedTitle; }
    public void setEditedTitle(String editedTitle) { this.editedTitle = editedTitle; }

    public String getEditedContent() { return editedContent; }
    public void setEditedContent(String editedContent) { this.editedContent = editedContent; }
}
