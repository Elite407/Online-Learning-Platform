package com.olp.controller;

import com.olp.dto.PresignedUrlRequest;
import com.olp.dto.PresignedUrlResponse;
import com.olp.service.storage.LocalStorageService;
import com.olp.service.storage.ObjectStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StorageControllerTest {

    @Mock
    private ObjectStorageService objectStorageService;

    @Mock
    private LocalStorageService localStorageService;

    private StorageController storageController;

    @BeforeEach
    void setUp() {
        storageController = new StorageController(objectStorageService, localStorageService);
    }

    @Test
    void testGeneratePresignedUploadUrl_Success() {
        when(objectStorageService.generatePresignedUploadUrl(eq("videos/test.mp4"), eq("video/mp4"), any(Duration.class)))
                .thenReturn("http://localhost:8080/api/storage/presigned/upload?key=videos/test.mp4");
        when(objectStorageService.getProviderName()).thenReturn("local");

        PresignedUrlRequest req = new PresignedUrlRequest("videos/test.mp4", "video/mp4", 1800L);
        ResponseEntity<PresignedUrlResponse> response = storageController.generatePresignedUploadUrl(req);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("videos/test.mp4", response.getBody().getKey());
        assertEquals("PUT", response.getBody().getHttpMethod());
        assertEquals(1800L, response.getBody().getExpirationSeconds());
    }

    @Test
    void testGeneratePresignedDownloadUrl_Success() {
        when(objectStorageService.generatePresignedDownloadUrl(eq("docs/spec.pdf"), any(Duration.class)))
                .thenReturn("http://localhost:8080/api/storage/presigned/download?key=docs/spec.pdf");
        when(objectStorageService.getProviderName()).thenReturn("s3");

        ResponseEntity<PresignedUrlResponse> response = storageController.generatePresignedDownloadUrl("docs/spec.pdf", 3600L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("docs/spec.pdf", response.getBody().getKey());
        assertEquals("GET", response.getBody().getHttpMethod());
        assertEquals("s3", response.getBody().getProvider());
    }

    @Test
    void testHandleLocalPresignedUpload_InvalidToken_ThrowsForbidden() {
        when(localStorageService.validateToken("UPLOAD", "key.txt", 123456L, "bad-token")).thenReturn(false);

        MockHttpServletRequest request = new MockHttpServletRequest();
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                storageController.handleLocalPresignedUpload("key.txt", 123456L, "bad-token", request));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void testHandleLocalPresignedUpload_ValidToken_Success() {
        when(localStorageService.validateToken("UPLOAD", "key.txt", 123456L, "good-token")).thenReturn(true);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent("upload-bytes".getBytes(StandardCharsets.UTF_8));
        request.setContentType("text/plain");

        ResponseEntity<Void> response = storageController.handleLocalPresignedUpload("key.txt", 123456L, "good-token", request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(objectStorageService, times(1)).upload(eq("key.txt"), any(), anyLong(), eq("text/plain"));
    }

    @Test
    void testHandleLocalPresignedDownload_ValidToken_ReturnsResource() {
        when(localStorageService.validateToken("DOWNLOAD", "key.txt", 123456L, "good-token")).thenReturn(true);
        when(objectStorageService.loadAsResource("key.txt")).thenReturn(new ByteArrayResource("content".getBytes()));

        ResponseEntity<Resource> response = storageController.handleLocalPresignedDownload("key.txt", 123456L, "good-token");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
    }
}
