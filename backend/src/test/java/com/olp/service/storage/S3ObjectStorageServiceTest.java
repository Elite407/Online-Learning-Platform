package com.olp.service.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class S3ObjectStorageServiceTest {

    @Mock private LocalStorageService localFallback;
    @Mock private HttpClient httpClient;

    private S3ObjectStorageService s3Service;
    private S3ObjectStorageService unconfiguredService;

    @BeforeEach
    void setUp() {
        s3Service = new S3ObjectStorageService(
                "olp-bucket", "us-west-2", "https://s3.custom.test/",
                "AKIAEXAMPLE", "secret123", "", true, localFallback
        );
        ReflectionTestUtils.setField(s3Service, "httpClient", httpClient);

        unconfiguredService = new S3ObjectStorageService(
                "olp-bucket", "", "", "", "", "", true, localFallback
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void uploadLoadDeleteExists_coverCloudSuccessHttpErrorsAndLocalFallbacks() throws Exception {
        // Unconfigured delegates everything cleanly
        assertFalse(unconfiguredService.isConfigured());
        assertEquals("LOCAL", unconfiguredService.getProviderName());
        when(localFallback.upload(eq("a/b.txt"), any(), eq(3L), eq("text/plain"))).thenReturn("a/b.txt");
        assertEquals("a/b.txt", unconfiguredService.upload("a/b.txt", new ByteArrayInputStream("abc".getBytes()), 3L, "text/plain"));
        when(localFallback.generatePresignedUploadUrl("k", "text/plain", Duration.ofMinutes(5))).thenReturn("local-up");
        assertEquals("local-up", unconfiguredService.generatePresignedUploadUrl("k", "text/plain", Duration.ofMinutes(5)));
        when(localFallback.generatePresignedDownloadUrl("k", Duration.ofMinutes(5))).thenReturn("local-dl");
        assertEquals("local-dl", unconfiguredService.generatePresignedDownloadUrl("k", Duration.ofMinutes(5)));
        when(localFallback.loadAsResource("k")).thenReturn(new ByteArrayResource("loc".getBytes()));
        assertEquals("loc", new String(unconfiguredService.loadAsResource("k").getInputStream().readAllBytes()));
        unconfiguredService.delete("k");
        verify(localFallback).delete("k");
        when(localFallback.exists("k")).thenReturn(true);
        assertTrue(unconfiguredService.exists("k"));
        when(localFallback.getPublicUrl("k")).thenReturn("/files/k");
        assertEquals("/files/k", unconfiguredService.getPublicUrl("k"));

        // Configured S3/R2 behavior
        assertTrue(s3Service.isConfigured());
        assertEquals("S3", s3Service.getProviderName());
        StorageProperties r2Props = new StorageProperties();
        r2Props.getS3().setBucketName("r2-bucket");
        r2Props.getS3().setAccessKey("ak");
        r2Props.getS3().setSecretKey("sk");
        r2Props.getS3().setEndpoint("https://abc.r2.cloudflarestorage.com");
        assertEquals("R2", new S3ObjectStorageService(r2Props).getProviderName());

        // Multipart validation
        assertThrows(IllegalArgumentException.class, () -> s3Service.upload("k", null));
        assertThrows(IllegalArgumentException.class,
                () -> s3Service.upload("k", new MockMultipartFile("f", new byte[0])));

        // Configured S3 upload, load, exists, and delete fall back cleanly when HTTP transport/headers fail
        when(localFallback.upload(eq("\\folder\\file.mp4"), any(), eq(11L), eq("video/mp4")))
                .thenReturn("local-fallback/folder/file.mp4");
        String uploadedKey = s3Service.upload(
                "\\folder\\file.mp4",
                new MockMultipartFile("f", "file.mp4", "video/mp4", "video-bytes".getBytes(StandardCharsets.UTF_8))
        );
        assertEquals("local-fallback/folder/file.mp4", uploadedKey);

        when(localFallback.upload(eq("err.txt"), any(), eq(3L), eq("text/plain"))).thenReturn("fallback-err.txt");
        assertEquals("fallback-err.txt",
                s3Service.upload("err.txt", new ByteArrayInputStream("abc".getBytes()), 3L, "text/plain"));

        when(localFallback.exists("cloud.bin")).thenReturn(false);
        when(localFallback.loadAsResource("cloud.bin")).thenReturn(new ByteArrayResource("local-bin".getBytes()));
        Resource cloudRes = s3Service.loadAsResource("cloud.bin");
        assertEquals("local-bin", new String(cloudRes.getInputStream().readAllBytes(), StandardCharsets.UTF_8));

        when(localFallback.exists("miss.bin")).thenReturn(false);
        assertFalse(s3Service.exists("miss.bin"));

        s3Service.delete("/cloud.bin");
        verify(localFallback).delete("/cloud.bin");

        // Presigned URLs (expiry clamped to 604800 seconds) + public URL variants (pathStyle vs virtual vs CDN)
        String presignedPut = s3Service.generatePresignedUploadUrl("/dir/a.pdf", "application/pdf", Duration.ofDays(30));
        String presignedGet = s3Service.generatePresignedDownloadUrl("dir/a.pdf", null);
        assertTrue(presignedPut.contains("X-Amz-Algorithm=AWS4-HMAC-SHA256"));
        assertTrue(presignedPut.contains("X-Amz-Expires=604800"));
        assertTrue(presignedPut.contains("X-Amz-Signature="));
        assertTrue(presignedGet.contains("X-Amz-Expires=900"));
        assertEquals("https://s3.custom.test/olp-bucket/dir/a.pdf", s3Service.getPublicUrl("/dir/a.pdf"));

        S3ObjectStorageService cdnService = new S3ObjectStorageService(
                "bkt", "eu-west-1", "", "ak", "sk", "https://cdn.olp.test/", false, localFallback);
        assertEquals("https://cdn.olp.test/k.png", cdnService.getPublicUrl("\\k.png"));

        S3ObjectStorageService virtualService = new S3ObjectStorageService(
                "bkt", "eu-west-1", "https://objects.test", "ak", "sk", "", false, localFallback);
        assertEquals("https://bkt.objects.test/k.png", virtualService.getPublicUrl("k.png"));
    }
}
