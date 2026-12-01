package com.olp.service.storage;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.Duration;

/**
 * Storage abstraction layer supporting Cloud Object Storage (AWS S3, Cloudflare R2, MinIO)
 * and Local Container Storage with pre-signed URLs and lifecycle management (Issue #277, FR-I13, FR-I14).
 */
public interface ObjectStorageService {

    /**
     * Uploads a file stream to object storage under the given key.
     *
     * @param key           Relative storage key/path (e.g., "profile-pictures/10/avatar.jpg")
     * @param inputStream   Source input stream
     * @param contentLength Size of the content in bytes
     * @param contentType   MIME type (e.g., "image/jpeg", "video/mp4")
     * @return Stored key or public URL
     */
    String upload(String key, InputStream inputStream, long contentLength, String contentType);

    /**
     * Uploads a multipart file to object storage under the given key.
     *
     * @param key  Relative storage key/path
     * @param file Multipart file
     * @return Stored key or public URL
     */
    String upload(String key, MultipartFile file);

    /**
     * Generates a pre-signed URL allowing a client to upload directly to object storage via HTTP PUT.
     *
     * @param key         Target storage key/path
     * @param contentType MIME type of the file to be uploaded
     * @param expiration  Duration until the pre-signed URL expires
     * @return Full pre-signed upload URL
     */
    String generatePresignedUploadUrl(String key, String contentType, Duration expiration);

    /**
     * Generates a pre-signed URL allowing a client to download/stream private content via HTTP GET.
     *
     * @param key        Target storage key/path
     * @param expiration Duration until the pre-signed URL expires
     * @return Full pre-signed download URL
     */
    String generatePresignedDownloadUrl(String key, Duration expiration);

    /**
     * Loads a stored object as a Spring Resource for local serving or streaming.
     *
     * @param key Storage key/path
     * @return Spring Resource
     */
    Resource loadAsResource(String key);

    /**
     * Deletes a stored file from storage.
     *
     * @param key Storage key/path
     */
    void delete(String key);

    /**
     * Checks if a file exists in storage.
     *
     * @param key Storage key/path
     * @return true if the file exists, false otherwise
     */
    boolean exists(String key);

    /**
     * Returns a public or routed URL for the given key.
     *
     * @param key Storage key/path
     * @return Public or routed URL
     */
    String getPublicUrl(String key);

    /**
     * Returns the name of the active storage provider (e.g., "S3", "R2", "LOCAL").
     */
    String getProviderName();
}
