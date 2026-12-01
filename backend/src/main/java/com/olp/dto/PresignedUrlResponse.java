package com.olp.dto;

import java.time.Instant;

public class PresignedUrlResponse {

    private String key;
    private String url;
    private String httpMethod;
    private Long expirationSeconds;
    private Instant expiresAt;
    private String provider;

    public PresignedUrlResponse() {}

    public PresignedUrlResponse(String key, String url, String httpMethod, Long expirationSeconds, String provider) {
        this.key = key;
        this.url = url;
        this.httpMethod = httpMethod;
        this.expirationSeconds = expirationSeconds;
        this.expiresAt = expirationSeconds != null ? Instant.now().plusSeconds(expirationSeconds) : null;
        this.provider = provider;
    }

    public PresignedUrlResponse(String key, String url, String httpMethod, Instant expiresAt, String provider) {
        this.key = key;
        this.url = url;
        this.httpMethod = httpMethod;
        this.expiresAt = expiresAt;
        this.expirationSeconds = expiresAt != null ? Math.max(0, expiresAt.getEpochSecond() - Instant.now().getEpochSecond()) : null;
        this.provider = provider;
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public void setHttpMethod(String httpMethod) {
        this.httpMethod = httpMethod;
    }

    public Long getExpirationSeconds() {
        return expirationSeconds;
    }

    public void setExpirationSeconds(Long expirationSeconds) {
        this.expirationSeconds = expirationSeconds;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }
}
