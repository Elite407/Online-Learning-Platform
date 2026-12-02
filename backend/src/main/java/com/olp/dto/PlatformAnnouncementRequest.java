package com.olp.dto;

public class PlatformAnnouncementRequest {
    private String title;
    private String content;
    private String targetSegment;
    private Integer targetCourseId;
    private Boolean sendEmail;

    public PlatformAnnouncementRequest() {}

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getTargetSegment() { return targetSegment; }
    public void setTargetSegment(String targetSegment) { this.targetSegment = targetSegment; }

    public Integer getTargetCourseId() { return targetCourseId; }
    public void setTargetCourseId(Integer targetCourseId) { this.targetCourseId = targetCourseId; }

    public Boolean getSendEmail() { return sendEmail; }
    public void setSendEmail(Boolean sendEmail) { this.sendEmail = sendEmail; }
}
