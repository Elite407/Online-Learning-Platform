package com.olp.dto;

public class NotificationTemplateRequest {
    private String name;
    private String channel;
    private String subject;
    private String bodyTemplate;
    private String placeholders;
    private Boolean active;

    public NotificationTemplateRequest() {}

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

    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}
