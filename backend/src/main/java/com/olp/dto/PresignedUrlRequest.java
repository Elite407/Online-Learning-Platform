package com.olp.dto;

import jakarta.validation.constraints.NotBlank;

public class PresignedUrlRequest {

    @NotBlank(message = "Storage key is required")
    private String key;

    private String contentType = "application/octet-stream";

    private Long expirationSeconds = 3600L; // default 1 hour

    public PresignedUrlRequest() {}

    public PresignedUrlRequest(String key, String contentType, Long expirationSeconds) {
        this.key = key;
        this.contentType = contentType;
        this.expirationSeconds = expirationSeconds;
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public Long getExpirationSeconds() {
        return expirationSeconds;
    }

    public void setExpirationSeconds(Long expirationSeconds) {
        this.expirationSeconds = expirationSeconds;
    }
}
