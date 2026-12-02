package com.olp.dto;

import java.time.LocalDateTime;

public class PlatformAnnouncementResponse {
    private Integer id;
    private String title;
    private String content;
    private String targetSegment;
    private Integer targetCourseId;
    private boolean sendEmail;
    private String status;
    private int recipientCount;
    private LocalDateTime sentAt;
    private LocalDateTime createdAt;

    public PlatformAnnouncementResponse() {}

    public PlatformAnnouncementResponse(Integer id, String title, String content, String targetSegment,
                                        Integer targetCourseId, boolean sendEmail, String status,
                                        int recipientCount, LocalDateTime sentAt, LocalDateTime createdAt) {
        this.id = id;
        this.title = title;
        this.content = content;
        this.targetSegment = targetSegment;
        this.targetCourseId = targetCourseId;
        this.sendEmail = sendEmail;
        this.status = status;
        this.recipientCount = recipientCount;
        this.sentAt = sentAt;
        this.createdAt = createdAt;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getTargetSegment() { return targetSegment; }
    public void setTargetSegment(String targetSegment) { this.targetSegment = targetSegment; }

    public Integer getTargetCourseId() { return targetCourseId; }
    public void setTargetCourseId(Integer targetCourseId) { this.targetCourseId = targetCourseId; }

    public boolean isSendEmail() { return sendEmail; }
    public void setSendEmail(boolean sendEmail) { this.sendEmail = sendEmail; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getRecipientCount() { return recipientCount; }
    public void setRecipientCount(int recipientCount) { this.recipientCount = recipientCount; }

    public LocalDateTime getSentAt() { return sentAt; }
    public void setSentAt(LocalDateTime sentAt) { this.sentAt = sentAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
