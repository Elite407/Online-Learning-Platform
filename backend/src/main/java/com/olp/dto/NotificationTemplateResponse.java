package com.olp.dto;

import java.time.LocalDateTime;

public class NotificationTemplateResponse {
    private Integer id;
    private String templateKey;
    private String name;
    private String channel;
    private String subject;
    private String bodyTemplate;
    private String placeholders;
    private boolean active;
    private LocalDateTime updatedAt;

    public NotificationTemplateResponse() {}

    public NotificationTemplateResponse(Integer id, String templateKey, String name, String channel,
                                        String subject, String bodyTemplate, String placeholders,
                                        boolean active, LocalDateTime updatedAt) {
        this.id = id;
        this.templateKey = templateKey;
        this.name = name;
        this.channel = channel;
        this.subject = subject;
        this.bodyTemplate = bodyTemplate;
        this.placeholders = placeholders;
        this.active = active;
        this.updatedAt = updatedAt;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public String getTemplateKey() { return templateKey; }
    public void setTemplateKey(String templateKey) { this.templateKey = templateKey; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }

    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }

    public String getBodyTemplate() { return bodyTemplate; }
    public void setBodyTemplate(String bodyTemplate) { this.bodyTemplate = bodyTemplate; }

    public String getPlaceholders() { return placeholders; }
    public void setPlaceholders(String placeholders) { this.placeholders = placeholders; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
