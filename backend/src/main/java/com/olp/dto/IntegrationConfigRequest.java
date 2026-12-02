package com.olp.dto;

/**
 * ADM-048 (FR-A32): Request payload to configure a third-party integration (payment gateway, CDN, AI service).
 */
public class IntegrationConfigRequest {

    private String providerName;
    private Boolean enabled;
    private String endpointUrl;
    private String apiKey;
    private String configJson;

    public IntegrationConfigRequest() {}

    public String getProviderName() { return providerName; }
    public void setProviderName(String providerName) { this.providerName = providerName; }

    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }

    public String getEndpointUrl() { return endpointUrl; }
    public void setEndpointUrl(String endpointUrl) { this.endpointUrl = endpointUrl; }

    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }

    public String getConfigJson() { return configJson; }
    public void setConfigJson(String configJson) { this.configJson = configJson; }
}
