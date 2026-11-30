package com.olp.service.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.Duration;

/**
 * Primary delegating facade that routes storage operations to the active provider (S3 / R2 / LOCAL)
 * with graceful fallback (Issue #277, FR-I13, FR-I14).
 */
@Primary
@Service("delegatingObjectStorageService")
public class DelegatingObjectStorageService implements ObjectStorageService {

    private static final Logger logger = LoggerFactory.getLogger(DelegatingObjectStorageService.class);

    private final LocalStorageService localStorageService;
    private final S3ObjectStorageService s3ObjectStorageService;
    private final StorageProperties storageProperties;

    public DelegatingObjectStorageService(
            LocalStorageService localStorageService,
            S3ObjectStorageService s3ObjectStorageService,
            StorageProperties storageProperties) {
        this.localStorageService = localStorageService;
        this.s3ObjectStorageService = s3ObjectStorageService;
        this.storageProperties = storageProperties;
    }

    public DelegatingObjectStorageService(
            StorageProperties storageProperties,
            LocalStorageService localStorageService,
            S3ObjectStorageService s3ObjectStorageService) {
        this(localStorageService, s3ObjectStorageService, storageProperties);
    }

    public ObjectStorageService getActiveService() {
        return getActive();
    }

    private ObjectStorageService getActive() {
        String provider = storageProperties.getProvider();
        if (("s3".equalsIgnoreCase(provider) || "r2".equalsIgnoreCase(provider))
                && s3ObjectStorageService.isConfigured()) {
            return s3ObjectStorageService;
        }
        return localStorageService;
    }

    @Override
    public String upload(String key, InputStream inputStream, long contentLength, String contentType) {
        return getActive().upload(key, inputStream, contentLength, contentType);
    }

    @Override
    public String upload(String key, MultipartFile file) {
        return getActive().upload(key, file);
    }

    @Override
    public String generatePresignedUploadUrl(String key, String contentType, Duration expiration) {
        return getActive().generatePresignedUploadUrl(key, contentType, expiration);
    }

    @Override
    public String generatePresignedDownloadUrl(String key, Duration expiration) {
        return getActive().generatePresignedDownloadUrl(key, expiration);
    }

    @Override
    public Resource loadAsResource(String key) {
        return getActive().loadAsResource(key);
    }

    @Override
    public void delete(String key) {
        getActive().delete(key);
    }

    @Override
    public boolean exists(String key) {
        return getActive().exists(key);
    }

    @Override
    public String getPublicUrl(String key) {
        return getActive().getPublicUrl(key);
    }

    @Override
    public String getProviderName() {
        return getActive().getProviderName();
    }
}
