package com.olp.service.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class ObjectStorageServiceTest {

    @TempDir
    Path tempDir;

    private LocalStorageService localStorageService;
    private StorageProperties properties;

    @BeforeEach
    void setUp() {
        properties = new StorageProperties();
        properties.setProvider("local");
        properties.setUploadDir(tempDir.toString());
        properties.setPublicBaseUrl("http://localhost:8080");

        localStorageService = new LocalStorageService(properties);
    }

    @Test
    void testUploadAndLoadAsResource_InputStream_Success() throws IOException {
        String key = "test-folder/sample.txt";
        byte[] content = "Hello Object Storage".getBytes(StandardCharsets.UTF_8);

        String path = localStorageService.upload(key, new ByteArrayInputStream(content), content.length, "text/plain");
        assertEquals(key, path);
        assertTrue(localStorageService.exists(key));

        Resource resource = localStorageService.loadAsResource(key);
        assertTrue(resource.exists());
        try (InputStream is = resource.getInputStream()) {
            assertEquals("Hello Object Storage", new String(is.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @Test
    void testUploadAndLoadAsResource_MultipartFile_Success() throws IOException {
        String key = "uploads/avatar.png";
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", new byte[]{1, 2, 3, 4});

        String path = localStorageService.upload(key, file);
        assertEquals(key, path);
        assertTrue(localStorageService.exists(key));

        Resource resource = localStorageService.loadAsResource(key);
        assertTrue(resource.exists());
        assertEquals(4, resource.contentLength());
    }

    @Test
    void testDelete_RemovesFile() {
        String key = "temp/to_delete.txt";
        byte[] content = "Delete me".getBytes(StandardCharsets.UTF_8);
        localStorageService.upload(key, new ByteArrayInputStream(content), content.length, "text/plain");

        assertTrue(localStorageService.exists(key));
        localStorageService.delete(key);
        assertFalse(localStorageService.exists(key));
    }

    @Test
    void testPathTraversal_Rejected() {
        assertThrows(IllegalArgumentException.class, () ->
                localStorageService.upload("../outside.txt", new ByteArrayInputStream(new byte[1]), 1, "text/plain"));

        assertThrows(IllegalArgumentException.class, () ->
                localStorageService.loadAsResource("../../etc/passwd"));
    }

    @Test
    void testPresignedUploadUrl_GenerationAndValidation() {
        String key = "videos/sample.mp4";
        String presignedUrl = localStorageService.generatePresignedUploadUrl(key, "video/mp4", Duration.ofMinutes(10));

        assertNotNull(presignedUrl);
        assertTrue(presignedUrl.contains("/api/storage/presigned/upload"));
        assertTrue(presignedUrl.contains("key="));
        assertTrue(presignedUrl.contains("expires="));
        assertTrue(presignedUrl.contains("token="));

        // Extract expires and token
        String expires = extractParam(presignedUrl, "expires");
        String token = extractParam(presignedUrl, "token");

        assertTrue(localStorageService.validateToken("UPLOAD", key, Long.parseLong(expires), token));
        assertFalse(localStorageService.validateToken("UPLOAD", "other-key.mp4", Long.parseLong(expires), token));
        assertFalse(localStorageService.validateToken("DOWNLOAD", key, Long.parseLong(expires), token));
        assertFalse(localStorageService.validateToken("UPLOAD", key, System.currentTimeMillis() / 1000L - 10, token));
    }

    @Test
    void testPresignedDownloadUrl_GenerationAndValidation() {
        String key = "documents/notes.pdf";
        String presignedUrl = localStorageService.generatePresignedDownloadUrl(key, Duration.ofMinutes(15));

        assertNotNull(presignedUrl);
        assertTrue(presignedUrl.contains("/api/storage/presigned/download"));
        assertTrue(presignedUrl.contains("key="));

        String expires = extractParam(presignedUrl, "expires");
        String token = extractParam(presignedUrl, "token");

        assertTrue(localStorageService.validateToken("DOWNLOAD", key, Long.parseLong(expires), token));
        assertFalse(localStorageService.validateToken("DOWNLOAD", key, Long.parseLong(expires), "invalid-token"));
    }

    @Test
    void testS3ObjectStorageService_PresignedUrls() {
        StorageProperties s3Props = new StorageProperties();
        s3Props.setProvider("s3");
        s3Props.getS3().setBucketName("olp-bucket");
        s3Props.getS3().setRegion("us-east-1");
        s3Props.getS3().setAccessKey("AKIAIOSFODNN7EXAMPLE");
        s3Props.getS3().setSecretKey("wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY");

        S3ObjectStorageService s3Service = new S3ObjectStorageService(s3Props);
        assertEquals("S3", s3Service.getProviderName());

        String uploadUrl = s3Service.generatePresignedUploadUrl("videos/sample.mp4", "video/mp4", Duration.ofMinutes(30));
        assertNotNull(uploadUrl);
        assertTrue(uploadUrl.contains("X-Amz-Algorithm=AWS4-HMAC-SHA256"));
        assertTrue(uploadUrl.contains("X-Amz-Credential="));
        assertTrue(uploadUrl.contains("X-Amz-Signature="));
        assertTrue(uploadUrl.contains("olp-bucket"));

        String downloadUrl = s3Service.generatePresignedDownloadUrl("videos/sample.mp4", Duration.ofMinutes(30));
        assertNotNull(downloadUrl);
        assertTrue(downloadUrl.contains("X-Amz-Signature="));
    }

    @Test
    void testDelegatingObjectStorageService() {
        DelegatingObjectStorageService delegator = new DelegatingObjectStorageService(
                localStorageService, null, properties);
        assertEquals("LOCAL", delegator.getProviderName());
        assertEquals("LOCAL", delegator.getActiveService().getProviderName());
    }

    private String extractParam(String url, String param) {
        String query = url.substring(url.indexOf('?') + 1);
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=");
            if (parts[0].equals(param)) {
                return parts[1];
            }
        }
        return null;
    }
}
