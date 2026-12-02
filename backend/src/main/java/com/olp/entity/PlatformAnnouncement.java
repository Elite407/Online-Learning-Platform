package com.olp.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * ADM-030 (FR-A27): Platform-wide or segmented broadcast announcement dispatched by admins.
 */
@Entity
@Table(name = "platform_announcements")
public class PlatformAnnouncement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "target_segment", nullable = false, length = 30)
    private String targetSegment = "ALL";

    @Column(name = "target_course_id")
    private Integer targetCourseId;

    @Column(name = "send_email", nullable = false)
    private boolean sendEmail = false;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "SENT";

    @Column(name = "recipient_count", nullable = false)
    private int recipientCount = 0;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public PlatformAnnouncement() {}

    public PlatformAnnouncement(String title, String content, String targetSegment, Integer targetCourseId,
                                boolean sendEmail, String status, int recipientCount,
                                User createdBy, LocalDateTime sentAt) {
        this.title = title;
        this.content = content;
        this.targetSegment = targetSegment != null ? targetSegment : "ALL";
        this.targetCourseId = targetCourseId;
        this.sendEmail = sendEmail;
        this.status = status != null ? status : "SENT";
        this.recipientCount = recipientCount;
        this.createdBy = createdBy;
        this.sentAt = sentAt;
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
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

    public User getCreatedBy() { return createdBy; }
    public void setCreatedBy(User createdBy) { this.createdBy = createdBy; }

    public LocalDateTime getSentAt() { return sentAt; }
    public void setSentAt(LocalDateTime sentAt) { this.sentAt = sentAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
