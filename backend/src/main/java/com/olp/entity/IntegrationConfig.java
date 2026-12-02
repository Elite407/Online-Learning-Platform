package com.olp.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * ADM-048 (FR-A32): Third-party integration configuration (Payment Gateway, CDN/Storage, AI Service).
 * Stores only masked API keys (never raw secrets in responses or logs).
 */
@Entity
@Table(name = "integration_configs")
public class IntegrationConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "integration_type", nullable = false, unique = true, length = 50)
    private String integrationType;

    @Column(name = "provider_name", nullable = false, length = 100)
    private String providerName;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "endpoint_url", length = 500)
    private String endpointUrl;

    @Column(name = "config_json", columnDefinition = "TEXT")
    private String configJson;

    @Column(name = "masked_api_key", length = 100)
    private String maskedApiKey;

    @Column(name = "status", nullable = false, length = 30)
    private String status = "CONFIGURED";

    @Column(name = "last_checked_at")
    private LocalDateTime lastCheckedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public IntegrationConfig() {}

    public IntegrationConfig(String integrationType, String providerName, boolean enabled,
                             String endpointUrl, String configJson, String maskedApiKey,
                             String status, User updatedBy) {
        this.integrationType = integrationType;
        this.providerName = providerName;
        this.enabled = enabled;
        this.endpointUrl = endpointUrl;
        this.configJson = configJson;
        this.maskedApiKey = maskedApiKey;
        this.status = status != null ? status : "CONFIGURED";
        this.updatedBy = updatedBy;
    }

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = LocalDateTime.now();
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public String getIntegrationType() { return integrationType; }
    public void setIntegrationType(String integrationType) { this.integrationType = integrationType; }

    public String getProviderName() { return providerName; }
    public void setProviderName(String providerName) { this.providerName = providerName; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getEndpointUrl() { return endpointUrl; }
    public void setEndpointUrl(String endpointUrl) { this.endpointUrl = endpointUrl; }

    public String getConfigJson() { return configJson; }
    public void setConfigJson(String configJson) { this.configJson = configJson; }

    public String getMaskedApiKey() { return maskedApiKey; }
    public void setMaskedApiKey(String maskedApiKey) { this.maskedApiKey = maskedApiKey; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getLastCheckedAt() { return lastCheckedAt; }
    public void setLastCheckedAt(LocalDateTime lastCheckedAt) { this.lastCheckedAt = lastCheckedAt; }

    public User getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(User updatedBy) { this.updatedBy = updatedBy; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
