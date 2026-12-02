package com.olp.service.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Local filesystem implementation of ObjectStorageService with directory traversal guards
 * and HMAC-signed pre-signed URL simulation for local/testing environments (Issue #277).
 */
@Service("localStorageService")
public class LocalStorageService implements ObjectStorageService {

    private static final Logger logger = LoggerFactory.getLogger(LocalStorageService.class);

    private final Path rootLocation;
    private final String publicBaseUrl;
    private final byte[] hmacKey;

    @Autowired
    public LocalStorageService(
            @Value("${app.upload.dir:uploads}") String uploadDir,
            @Value("${app.public-api-url:http://localhost:8080}") String publicBaseUrl,
            @Value("${app.jwt.secret:dev-local-storage-hmac-secret-key-32-chars-minimum}") String signingSecret) {
        this.rootLocation = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.publicBaseUrl = publicBaseUrl != null ? publicBaseUrl.replaceAll("/+$", "") : "http://localhost:8080";
        this.hmacKey = signingSecret.getBytes(StandardCharsets.UTF_8);

        try {
            Files.createDirectories(this.rootLocation);
        } catch (IOException e) {
            logger.warn("Could not initialize local storage root directory {}: {}", this.rootLocation, e.getMessage());
        }
    }

    public LocalStorageService(String uploadDir) {
        this(uploadDir, "http://localhost:8080", "dev-local-storage-hmac-secret-key-32-chars-minimum");
    }

    public LocalStorageService(StorageProperties properties) {
        this(
                properties != null && properties.getUploadDir() != null ? properties.getUploadDir() : "uploads",
                properties != null && properties.getPublicBaseUrl() != null ? properties.getPublicBaseUrl() : "http://localhost:8080",
                "dev-local-storage-hmac-secret-key-32-chars-minimum"
        );
    }

    @Override
    public String upload(String key, InputStream inputStream, long contentLength, String contentType) {
        Path targetPath = resolveAndValidate(key);
        try {
            if (targetPath.getParent() != null) {
                Files.createDirectories(targetPath.getParent());
            }
            Files.copy(inputStream, targetPath, StandardCopyOption.REPLACE_EXISTING);
            return key;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to store object under key: " + key, e);
        }
    }

    @Override
    public String upload(String key, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Cannot upload empty file to storage");
        }
        try (InputStream is = file.getInputStream()) {
            return upload(key, is, file.getSize(), file.getContentType());
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read multipart stream for key: " + key, e);
        }
    }

    @Override
    public String generatePresignedUploadUrl(String key, String contentType, Duration expiration) {
        long expiresEpoch = Instant.now().plus(expiration != null ? expiration : Duration.ofMinutes(15)).getEpochSecond();
        String signature = computeSignature(key, "upload", expiresEpoch);
        return String.format("%s/api/storage/presigned/upload?key=%s&expires=%d&token=%s&sig=%s",
                publicBaseUrl, urlEncode(key), expiresEpoch, signature, signature);
    }

    @Override
    public String generatePresignedDownloadUrl(String key, Duration expiration) {
        long expiresEpoch = Instant.now().plus(expiration != null ? expiration : Duration.ofMinutes(15)).getEpochSecond();
        String signature = computeSignature(key, "download", expiresEpoch);
        return String.format("%s/api/storage/presigned/download?key=%s&expires=%d&token=%s&sig=%s",
                publicBaseUrl, urlEncode(key), expiresEpoch, signature, signature);
    }

    @Override
    public Resource loadAsResource(String key) {
        Path filePath = resolveAndValidate(key);
        try {
            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            } else {
                throw new IllegalArgumentException("Resource not found or unreadable for key: " + key);
            }
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException("Invalid storage key URI: " + key, e);
        }
    }

    @Override
    public void delete(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        try {
            Path targetPath = resolveAndValidate(key);
            Files.deleteIfExists(targetPath);
        } catch (IOException e) {
            logger.warn("Failed to delete local storage object {}: {}", key, e.getMessage());
        }
    }

    @Override
    public boolean exists(String key) {
        if (key == null || key.isBlank()) {
            return false;
        }
        try {
            Path targetPath = resolveAndValidate(key);
            return Files.exists(targetPath);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @Override
    public String getPublicUrl(String key) {
        if (key == null || key.isBlank()) {
            return "";
        }
        return publicBaseUrl + "/api/storage/files/" + key.replaceAll("^/+", "");
    }

    @Override
    public String getProviderName() {
        return "LOCAL";
    }

    /**
     * Convenience method validating action, key, expiration, and signature token.
     */
    public boolean validateToken(String action, String key, long expiresEpoch, String token) {
        return validatePresignedToken(key, action != null ? action.toLowerCase() : "", expiresEpoch, token);
    }

    /**
     * Validates an HMAC signature token for presigned upload/download requests.
     */
    public boolean validatePresignedToken(String key, String action, long expiresEpoch, String providedSignature) {
        if (key == null || action == null || providedSignature == null) {
            return false;
        }
        if (Instant.now().getEpochSecond() > expiresEpoch) {
            logger.warn("Presigned token for key {} expired at {}", key, expiresEpoch);
            return false;
        }
        String expected = computeSignature(key, action, expiresEpoch);
        return expected.equalsIgnoreCase(providedSignature);
    }

    private Path resolveAndValidate(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Storage key cannot be empty");
        }
        String normalizedKey = key.replace('\\', '/').replaceAll("^/+", "");
        Path resolved = rootLocation.resolve(normalizedKey).normalize();
        if (!resolved.startsWith(rootLocation)) {
            throw new IllegalArgumentException("Path traversal attempt detected: " + key);
        }
        return resolved;
    }

    private String computeSignature(String key, String action, long expiresEpoch) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            String payload = key + ":" + action + ":" + expiresEpoch;
            byte[] rawHmac = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(rawHmac);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to calculate storage token signature", e);
        }
    }

    private String urlEncode(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }
}
