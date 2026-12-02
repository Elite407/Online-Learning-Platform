package com.olp.dto;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * ADM-032 (FR-A29): Platform-wide settings response (certificate template, AI assistant availability, gamification flags).
 */
public class PlatformSettingsResponse {

    private String certificateTemplate;
    private String certificateIssuerName;
    private boolean aiAssistantEnabled;
    private boolean gamificationEnabled;
    private Map<String, String> additionalSettings;
    private LocalDateTime updatedAt;

    public PlatformSettingsResponse() {}

    public PlatformSettingsResponse(String certificateTemplate, String certificateIssuerName,
                                    boolean aiAssistantEnabled, boolean gamificationEnabled,
                                    Map<String, String> additionalSettings, LocalDateTime updatedAt) {
        this.certificateTemplate = certificateTemplate;
        this.certificateIssuerName = certificateIssuerName;
        this.aiAssistantEnabled = aiAssistantEnabled;
        this.gamificationEnabled = gamificationEnabled;
        this.additionalSettings = additionalSettings;
        this.updatedAt = updatedAt;
    }

    public String getCertificateTemplate() { return certificateTemplate; }
    public void setCertificateTemplate(String certificateTemplate) { this.certificateTemplate = certificateTemplate; }

    public String getCertificateIssuerName() { return certificateIssuerName; }
    public void setCertificateIssuerName(String certificateIssuerName) { this.certificateIssuerName = certificateIssuerName; }

    public boolean isAiAssistantEnabled() { return aiAssistantEnabled; }
    public void setAiAssistantEnabled(boolean aiAssistantEnabled) { this.aiAssistantEnabled = aiAssistantEnabled; }

    public boolean isGamificationEnabled() { return gamificationEnabled; }
    public void setGamificationEnabled(boolean gamificationEnabled) { this.gamificationEnabled = gamificationEnabled; }

    public Map<String, String> getAdditionalSettings() { return additionalSettings; }
    public void setAdditionalSettings(Map<String, String> additionalSettings) { this.additionalSettings = additionalSettings; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
