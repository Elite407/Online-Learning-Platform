package com.olp.dto;

import java.time.LocalDateTime;

/**
 * ADM-048 (FR-A32): Integration configuration response (secrets masked).
 */
public class IntegrationConfigResponse {

    private String integrationType;
    private String providerName;
    private boolean enabled;
    private String endpointUrl;
    private String maskedApiKey;
    private String configJson;
    private String status;
    private LocalDateTime lastCheckedAt;
    private LocalDateTime updatedAt;

    public IntegrationConfigResponse() {}

    public IntegrationConfigResponse(String integrationType, String providerName, boolean enabled,
                                     String endpointUrl, String maskedApiKey, String configJson,
                                     String status, LocalDateTime lastCheckedAt, LocalDateTime updatedAt) {
        this.integrationType = integrationType;
        this.providerName = providerName;
        this.enabled = enabled;
        this.endpointUrl = endpointUrl;
        this.maskedApiKey = maskedApiKey;
        this.configJson = configJson;
        this.status = status;
        this.lastCheckedAt = lastCheckedAt;
        this.updatedAt = updatedAt;
    }

    public String getIntegrationType() { return integrationType; }
    public void setIntegrationType(String integrationType) { this.integrationType = integrationType; }

    public String getProviderName() { return providerName; }
    public void setProviderName(String providerName) { this.providerName = providerName; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getEndpointUrl() { return endpointUrl; }
    public void setEndpointUrl(String endpointUrl) { this.endpointUrl = endpointUrl; }

    public String getMaskedApiKey() { return maskedApiKey; }
    public void setMaskedApiKey(String maskedApiKey) { this.maskedApiKey = maskedApiKey; }

    public String getConfigJson() { return configJson; }
    public void setConfigJson(String configJson) { this.configJson = configJson; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getLastCheckedAt() { return lastCheckedAt; }
    public void setLastCheckedAt(LocalDateTime lastCheckedAt) { this.lastCheckedAt = lastCheckedAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
