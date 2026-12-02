package com.olp.dto;

import java.util.Map;

/**
 * ADM-032 (FR-A29): Request payload to update platform-wide settings.
 */
public class PlatformSettingsUpdateRequest {

    private String certificateTemplate;
    private String certificateIssuerName;
    private Boolean aiAssistantEnabled;
    private Boolean gamificationEnabled;
    private Map<String, String> additionalSettings;

    public PlatformSettingsUpdateRequest() {}

    public String getCertificateTemplate() { return certificateTemplate; }
    public void setCertificateTemplate(String certificateTemplate) { this.certificateTemplate = certificateTemplate; }

    public String getCertificateIssuerName() { return certificateIssuerName; }
    public void setCertificateIssuerName(String certificateIssuerName) { this.certificateIssuerName = certificateIssuerName; }

    public Boolean getAiAssistantEnabled() { return aiAssistantEnabled; }
    public void setAiAssistantEnabled(Boolean aiAssistantEnabled) { this.aiAssistantEnabled = aiAssistantEnabled; }

    public Boolean getGamificationEnabled() { return gamificationEnabled; }
    public void setGamificationEnabled(Boolean gamificationEnabled) { this.gamificationEnabled = gamificationEnabled; }

    public Map<String, String> getAdditionalSettings() { return additionalSettings; }
    public void setAdditionalSettings(Map<String, String> additionalSettings) { this.additionalSettings = additionalSettings; }
}
