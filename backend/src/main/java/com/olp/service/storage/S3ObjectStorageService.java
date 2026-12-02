package com.olp.service.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;

/**
 * Cloud Object Storage implementation supporting AWS S3, Cloudflare R2, MinIO, and S3-compatible APIs
 * via standard AWS SigV4 REST protocol with pre-signed PUT/GET URLs (Issue #277, FR-I13, FR-I14).
 */
@Service("s3ObjectStorageService")
public class S3ObjectStorageService implements ObjectStorageService {

    private static final Logger logger = LoggerFactory.getLogger(S3ObjectStorageService.class);

    private static final DateTimeFormatter ISO_BASIC_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private static final DateTimeFormatter DATE_ONLY_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final String bucketName;
    private final String region;
    private final String endpoint;
    private final String accessKey;
    private final String secretKey;
    private final String publicBaseUrl;
    private final boolean pathStyle;
    private final LocalStorageService localFallback;
    private final HttpClient httpClient;

    @Autowired
    public S3ObjectStorageService(
            @Value("${app.storage.s3.bucket-name:olp-storage}") String bucketName,
            @Value("${app.storage.s3.region:us-east-1}") String region,
            @Value("${app.storage.s3.endpoint:}") String endpoint,
            @Value("${app.storage.s3.access-key:}") String accessKey,
            @Value("${app.storage.s3.secret-key:}") String secretKey,
            @Value("${app.storage.s3.public-base-url:}") String publicBaseUrl,
            @Value("${app.storage.s3.path-style-access:true}") boolean pathStyle,
            LocalStorageService localFallback) {
        this.bucketName = bucketName != null ? bucketName.trim() : "olp-storage";
        this.region = (region != null && !region.isBlank()) ? region.trim() : "us-east-1";
        this.endpoint = (endpoint != null && !endpoint.isBlank()) ? endpoint.trim().replaceAll("/+$", "") : "";
        this.accessKey = accessKey != null ? accessKey.trim() : "";
        this.secretKey = secretKey != null ? secretKey.trim() : "";
        this.publicBaseUrl = (publicBaseUrl != null && !publicBaseUrl.isBlank()) ? publicBaseUrl.trim().replaceAll("/+$", "") : "";
        this.pathStyle = pathStyle;
        this.localFallback = localFallback;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public S3ObjectStorageService(StorageProperties properties) {
        this(
                properties.getS3().getBucketName(),
                properties.getS3().getRegion(),
                properties.getS3().getEndpoint(),
                properties.getS3().getAccessKey(),
                properties.getS3().getSecretKey(),
                properties.getPublicBaseUrl(),
                properties.getS3().isPathStyleAccess(),
                null
        );
    }

    public boolean isConfigured() {
        return !accessKey.isBlank() && !secretKey.isBlank() && !bucketName.isBlank();
    }

    @Override
    public String upload(String key, InputStream inputStream, long contentLength, String contentType) {
        if (!isConfigured()) {
            logger.info("Cloud object storage not configured with credentials; delegating upload for {} to local storage", key);
            return localFallback.upload(key, inputStream, contentLength, contentType);
        }

        String safeType = (contentType != null && !contentType.isBlank()) ? contentType : "application/octet-stream";
        String normalizedKey = normalizeKey(key);
        URI uri = buildResourceUri(normalizedKey);

        try {
            byte[] data = inputStream.readAllBytes();
            ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
            String amzDate = now.format(ISO_BASIC_FORMATTER);
            String payloadHash = hexHash(data);

            HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                    .method("PUT", HttpRequest.BodyPublishers.ofByteArray(data))
                    .header("Content-Type", safeType)
                    .header("x-amz-date", amzDate)
                    .header("x-amz-content-sha256", payloadHash);

            String host = uri.getHost() + (uri.getPort() > 0 && uri.getPort() != 80 && uri.getPort() != 443 ? ":" + uri.getPort() : "");
            builder.header("Host", host);

            String authHeader = buildAuthorizationHeader("PUT", uri, "host;x-amz-content-sha256;x-amz-date",
                    "host:" + host + "\nx-amz-content-sha256:" + payloadHash + "\nx-amz-date:" + amzDate + "\n",
                    payloadHash, now);
            builder.header("Authorization", authHeader);

            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                logger.info("Successfully uploaded object to cloud storage under key: {}", normalizedKey);
                return normalizedKey;
            } else {
                logger.warn("Cloud storage upload failed with HTTP {}: {}. Falling back to local storage.", response.statusCode(), response.body());
                return localFallback.upload(key, new java.io.ByteArrayInputStream(data), data.length, contentType);
            }
        } catch (Exception e) {
            logger.error("Exception during cloud storage upload for {}: {}. Falling back to local storage.", key, e.getMessage());
            return localFallback.upload(key, inputStream, contentLength, contentType);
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
            throw new IllegalStateException("Failed to read file for storage upload", e);
        }
    }

    @Override
    public String generatePresignedUploadUrl(String key, String contentType, Duration expiration) {
        if (!isConfigured()) {
            return localFallback.generatePresignedUploadUrl(key, contentType, expiration);
        }
        return generateSigV4PresignedUrl("PUT", key, expiration != null ? expiration : Duration.ofMinutes(15));
    }

    @Override
    public String generatePresignedDownloadUrl(String key, Duration expiration) {
        if (!isConfigured()) {
            return localFallback.generatePresignedDownloadUrl(key, expiration);
        }
        return generateSigV4PresignedUrl("GET", key, expiration != null ? expiration : Duration.ofMinutes(15));
    }

    @Override
    public Resource loadAsResource(String key) {
        if (!isConfigured() || localFallback.exists(key)) {
            return localFallback.loadAsResource(key);
        }

        String normalizedKey = normalizeKey(key);
        URI uri = buildResourceUri(normalizedKey);
        try {
            ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
            String amzDate = now.format(ISO_BASIC_FORMATTER);
            String emptyHash = hexHash(new byte[0]);
            String host = uri.getHost() + (uri.getPort() > 0 && uri.getPort() != 80 && uri.getPort() != 443 ? ":" + uri.getPort() : "");

            HttpRequest request = HttpRequest.newBuilder(uri)
                    .GET()
                    .header("x-amz-date", amzDate)
                    .header("x-amz-content-sha256", emptyHash)
                    .header("Host", host)
                    .header("Authorization", buildAuthorizationHeader("GET", uri,
                            "host;x-amz-content-sha256;x-amz-date",
                            "host:" + host + "\nx-amz-content-sha256:" + emptyHash + "\nx-amz-date:" + amzDate + "\n",
                            emptyHash, now))
                    .build();

            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return new ByteArrayResource(response.body(), normalizedKey);
            }
        } catch (Exception e) {
            logger.warn("Could not retrieve object {} from cloud storage: {}", key, e.getMessage());
        }

        return localFallback.loadAsResource(key);
    }

    @Override
    public void delete(String key) {
        if (!isConfigured()) {
            localFallback.delete(key);
            return;
        }

        String normalizedKey = normalizeKey(key);
        URI uri = buildResourceUri(normalizedKey);
        try {
            ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
            String amzDate = now.format(ISO_BASIC_FORMATTER);
            String emptyHash = hexHash(new byte[0]);
            String host = uri.getHost() + (uri.getPort() > 0 && uri.getPort() != 80 && uri.getPort() != 443 ? ":" + uri.getPort() : "");

            HttpRequest request = HttpRequest.newBuilder(uri)
                    .DELETE()
                    .header("x-amz-date", amzDate)
                    .header("x-amz-content-sha256", emptyHash)
                    .header("Host", host)
                    .header("Authorization", buildAuthorizationHeader("DELETE", uri,
                            "host;x-amz-content-sha256;x-amz-date",
                            "host:" + host + "\nx-amz-content-sha256:" + emptyHash + "\nx-amz-date:" + amzDate + "\n",
                            emptyHash, now))
                    .build();

            httpClient.send(request, HttpResponse.BodyHandlers.discarding());
        } catch (Exception e) {
            logger.warn("Exception deleting cloud object {}: {}", key, e.getMessage());
        }
        localFallback.delete(key);
    }

    @Override
    public boolean exists(String key) {
        if (!isConfigured()) {
            return localFallback.exists(key);
        }

        String normalizedKey = normalizeKey(key);
        URI uri = buildResourceUri(normalizedKey);
        try {
            ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
            String amzDate = now.format(ISO_BASIC_FORMATTER);
            String emptyHash = hexHash(new byte[0]);
            String host = uri.getHost() + (uri.getPort() > 0 && uri.getPort() != 80 && uri.getPort() != 443 ? ":" + uri.getPort() : "");

            HttpRequest request = HttpRequest.newBuilder(uri)
                    .method("HEAD", HttpRequest.BodyPublishers.noBody())
                    .header("x-amz-date", amzDate)
                    .header("x-amz-content-sha256", emptyHash)
                    .header("Host", host)
                    .header("Authorization", buildAuthorizationHeader("HEAD", uri,
                            "host;x-amz-content-sha256;x-amz-date",
                            "host:" + host + "\nx-amz-content-sha256:" + emptyHash + "\nx-amz-date:" + amzDate + "\n",
                            emptyHash, now))
                    .build();

            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() == 200) {
                return true;
            }
        } catch (Exception e) {
            logger.debug("Cloud object existence check error: {}", e.getMessage());
        }

        return localFallback.exists(key);
    }

    @Override
    public String getPublicUrl(String key) {
        String normalizedKey = normalizeKey(key);
        if (!publicBaseUrl.isBlank()) {
            return publicBaseUrl + "/" + normalizedKey;
        }
        if (isConfigured()) {
            return buildResourceUri(normalizedKey).toString();
        }
        return localFallback.getPublicUrl(key);
    }

    @Override
    public String getProviderName() {
        if (!isConfigured()) {
            return "LOCAL";
        }
        if (endpoint.contains("r2.cloudflarestorage.com") || endpoint.contains("r2.dev")) {
            return "R2";
        }
        return "S3";
    }

    private String generateSigV4PresignedUrl(String httpMethod, String key, Duration duration) {
        String normalizedKey = normalizeKey(key);
        URI uri = buildResourceUri(normalizedKey);
        ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
        String amzDate = now.format(ISO_BASIC_FORMATTER);
        String dateOnly = now.format(DATE_ONLY_FORMATTER);
        long expiresSeconds = Math.min(604800, duration.getSeconds()); // Max 7 days

        String credentialScope = dateOnly + "/" + region + "/s3/aws4_request";
        String host = uri.getHost() + (uri.getPort() > 0 && uri.getPort() != 80 && uri.getPort() != 443 ? ":" + uri.getPort() : "");

        String canonicalQueryString = "X-Amz-Algorithm=AWS4-HMAC-SHA256" +
                "&X-Amz-Credential=" + urlEncode(accessKey + "/" + credentialScope) +
                "&X-Amz-Date=" + amzDate +
                "&X-Amz-Expires=" + expiresSeconds +
                "&X-Amz-SignedHeaders=host";

        String canonicalUri = uri.getRawPath();
        String canonicalRequest = httpMethod + "\n" +
                canonicalUri + "\n" +
                canonicalQueryString + "\n" +
                "host:" + host + "\n\n" +
                "host\n" +
                "UNSIGNED-PAYLOAD";

        String stringToSign = "AWS4-HMAC-SHA256\n" +
                amzDate + "\n" +
                credentialScope + "\n" +
                hexHash(canonicalRequest.getBytes(StandardCharsets.UTF_8));

        byte[] signingKey = deriveSigningKey(secretKey, dateOnly, region, "s3");
        String signature = hmacHex(signingKey, stringToSign);

        return uri + "?" + canonicalQueryString + "&X-Amz-Signature=" + signature;
    }

    private String buildAuthorizationHeader(String httpMethod, URI uri, String signedHeaders,
                                           String canonicalHeaders, String payloadHash, ZonedDateTime now) {
        String dateOnly = now.format(DATE_ONLY_FORMATTER);
        String amzDate = now.format(ISO_BASIC_FORMATTER);
        String credentialScope = dateOnly + "/" + region + "/s3/aws4_request";

        String canonicalRequest = httpMethod + "\n" +
                uri.getRawPath() + "\n" +
                (uri.getRawQuery() != null ? uri.getRawQuery() : "") + "\n" +
                canonicalHeaders + "\n" +
                signedHeaders + "\n" +
                payloadHash;

        String stringToSign = "AWS4-HMAC-SHA256\n" +
                amzDate + "\n" +
                credentialScope + "\n" +
                hexHash(canonicalRequest.getBytes(StandardCharsets.UTF_8));

        byte[] signingKey = deriveSigningKey(secretKey, dateOnly, region, "s3");
        String signature = hmacHex(signingKey, stringToSign);

        return "AWS4-HMAC-SHA256 Credential=" + accessKey + "/" + credentialScope +
                ", SignedHeaders=" + signedHeaders +
                ", Signature=" + signature;
    }

    private URI buildResourceUri(String normalizedKey) {
        if (!endpoint.isBlank()) {
            if (pathStyle) {
                return URI.create(endpoint + "/" + bucketName + "/" + normalizedKey);
            } else {
                return URI.create(endpoint.replaceFirst("://", "://" + bucketName + ".") + "/" + normalizedKey);
            }
        } else {
            return URI.create("https://" + bucketName + ".s3." + region + ".amazonaws.com/" + normalizedKey);
        }
    }

    private String normalizeKey(String key) {
        if (key == null) return "";
        return key.replace('\\', '/').replaceAll("^/+", "");
    }

    private byte[] deriveSigningKey(String secretKey, String date, String region, String service) {
        byte[] kDate = hmac(("AWS4" + secretKey).getBytes(StandardCharsets.UTF_8), date);
        byte[] kRegion = hmac(kDate, region);
        byte[] kService = hmac(kRegion, service);
        return hmac(kService, "aws4_request");
    }

    private byte[] hmac(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("Failed computing HMAC", e);
        }
    }

    private String hmacHex(byte[] key, String data) {
        return HexFormat.of().formatHex(hmac(key, data));
    }

    private String hexHash(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(data));
        } catch (Exception e) {
            throw new IllegalStateException("Failed computing SHA-256", e);
        }
    }

    private String urlEncode(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }
}
