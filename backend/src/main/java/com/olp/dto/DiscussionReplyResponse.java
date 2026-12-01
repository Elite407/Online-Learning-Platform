package com.olp.dto;

import com.olp.entity.CourseDiscussionReply;
import com.olp.entity.DiscussionReply;

import java.time.LocalDateTime;

public class DiscussionReplyResponse {

    private Integer id;
    private Integer discussionId;
    private Integer userId;
    private Integer authorId;
    private String authorName;
    private String authorRole;
    private String content;
    private Boolean isInstructorReply;
    private Boolean isAcceptedAnswer;
    private boolean officialAnswer;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public DiscussionReplyResponse() {
    }

    public static DiscussionReplyResponse fromEntity(CourseDiscussionReply reply) {
        if (reply == null) return null;
        DiscussionReplyResponse response = new DiscussionReplyResponse();
        response.setId(reply.getId());
        if (reply.getDiscussion() != null) {
            response.setDiscussionId(reply.getDiscussion().getId());
        }
        if (reply.getAuthor() != null) {
            response.setAuthorId(reply.getAuthor().getId());
            response.setUserId(reply.getAuthor().getId());
            response.setAuthorName(reply.getAuthor().getName());
        }
        response.setAuthorRole(reply.getAuthorRole());
        response.setContent(reply.getContent());
        response.setOfficialAnswer(reply.isOfficialAnswer());
        response.setIsInstructorReply("instructor".equalsIgnoreCase(reply.getAuthorRole()) || "admin".equalsIgnoreCase(reply.getAuthorRole()));
        response.setIsAcceptedAnswer(reply.isOfficialAnswer());
        response.setCreatedAt(reply.getCreatedAt());
        response.setUpdatedAt(reply.getUpdatedAt());
        return response;
    }

    public static DiscussionReplyResponse fromEntity(DiscussionReply entity) {
        if (entity == null) return null;
        DiscussionReplyResponse dto = new DiscussionReplyResponse();
        dto.setId(entity.getId());
        if (entity.getDiscussion() != null) {
            dto.setDiscussionId(entity.getDiscussion().getId());
        }
        if (entity.getUser() != null) {
            dto.setUserId(entity.getUser().getId());
            dto.setAuthorId(entity.getUser().getId());
            dto.setAuthorName(entity.getUser().getName());
            dto.setAuthorRole(entity.getUser().getRole() != null ? entity.getUser().getRole() : "STUDENT");
        }
        dto.setContent(entity.getContent());
        dto.setIsInstructorReply(entity.getIsInstructorReply());
        dto.setIsAcceptedAnswer(entity.getIsAcceptedAnswer());
        dto.setOfficialAnswer(Boolean.TRUE.equals(entity.getIsAcceptedAnswer()) || Boolean.TRUE.equals(entity.getIsInstructorReply()));
        dto.setCreatedAt(entity.getCreatedAt());
        dto.setUpdatedAt(entity.getUpdatedAt());
        return dto;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Integer getDiscussionId() {
        return discussionId;
    }

    public void setDiscussionId(Integer discussionId) {
        this.discussionId = discussionId;
    }

    public Integer getUserId() {
        return userId;
    }

    public void setUserId(Integer userId) {
        this.userId = userId;
    }

    public Integer getAuthorId() {
        return authorId;
    }

    public void setAuthorId(Integer authorId) {
        this.authorId = authorId;
    }

    public String getAuthorName() {
        return authorName;
    }

    public void setAuthorName(String authorName) {
        this.authorName = authorName;
    }

    public String getAuthorRole() {
        return authorRole;
    }

    public void setAuthorRole(String authorRole) {
        this.authorRole = authorRole;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public Boolean getIsInstructorReply() {
        return isInstructorReply;
    }

    public void setIsInstructorReply(Boolean isInstructorReply) {
        this.isInstructorReply = isInstructorReply;
    }

    public Boolean getIsAcceptedAnswer() {
        return isAcceptedAnswer;
    }

    public void setIsAcceptedAnswer(Boolean isAcceptedAnswer) {
        this.isAcceptedAnswer = isAcceptedAnswer;
    }

    public boolean isOfficialAnswer() {
        return officialAnswer;
    }

    public void setOfficialAnswer(boolean officialAnswer) {
        this.officialAnswer = officialAnswer;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
