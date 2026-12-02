package com.olp.dto;

import jakarta.validation.constraints.NotBlank;

public class DiscussionReplyRequest {

    @NotBlank(message = "Content is required")
    private String content;

    private String body;
    private boolean officialAnswer;

    public DiscussionReplyRequest() {
    }

    public DiscussionReplyRequest(String content) {
        this.content = content;
        this.body = content;
    }

    public DiscussionReplyRequest(String body, boolean officialAnswer) {
        this.body = body;
        this.content = body;
        this.officialAnswer = officialAnswer;
    }

    public String getContent() {
        return (content != null && !content.isBlank()) ? content : body;
    }

    public void setContent(String content) {
        this.content = content;
        if (this.body == null) {
            this.body = content;
        }
    }

    public String getBody() {
        return (body != null && !body.isBlank()) ? body : content;
    }

    public void setBody(String body) {
        this.body = body;
        if (this.content == null) {
            this.content = body;
        }
    }

    public boolean isOfficialAnswer() {
        return officialAnswer;
    }

    public void setOfficialAnswer(boolean officialAnswer) {
        this.officialAnswer = officialAnswer;
    }
}
