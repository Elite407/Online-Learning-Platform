package com.olp.controller;

import com.olp.dto.PresignedUrlRequest;
import com.olp.dto.PresignedUrlResponse;
import com.olp.service.storage.LocalStorageService;
import com.olp.service.storage.ObjectStorageService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;

/**
 * Controller exposing Cloud Object Storage presigned URLs, local simulation endpoints,
 * and public file streaming (Issue #277, FR-I13, FR-I14).
 */
@RestController
@RequestMapping("/api/storage")
public class StorageController {

    private final ObjectStorageService objectStorageService;
    private final LocalStorageService localStorageService;

    public StorageController(ObjectStorageService objectStorageService, LocalStorageService localStorageService) {
        this.objectStorageService = objectStorageService;
        this.localStorageService = localStorageService;
    }

    /**
     * Generate a pre-signed URL for client-side direct upload via HTTP PUT.
     */
    @PostMapping("/presigned-upload-url")
    @PreAuthorize("hasAnyRole('instructor', 'admin')")
    public ResponseEntity<PresignedUrlResponse> generatePresignedUploadUrl(@Valid @RequestBody PresignedUrlRequest request) {
        Duration duration = Duration.ofSeconds(request.getExpirationSeconds() != null ? request.getExpirationSeconds() : 3600L);
        String url = objectStorageService.generatePresignedUploadUrl(request.getKey(), request.getContentType(), duration);
        return ResponseEntity.ok(new PresignedUrlResponse(
                request.getKey(), url, "PUT", duration.getSeconds(), objectStorageService.getProviderName()
        ));
    }

    /**
     * Generate a pre-signed URL for client-side direct download/streaming via HTTP GET.
     */
    @GetMapping("/presigned-download-url")
    public ResponseEntity<PresignedUrlResponse> generatePresignedDownloadUrl(
            @RequestParam String key,
            @RequestParam(required = false, defaultValue = "3600") Long expirationSeconds) {
        Duration duration = Duration.ofSeconds(expirationSeconds != null ? expirationSeconds : 3600L);
        String url = objectStorageService.generatePresignedDownloadUrl(key, duration);
        return ResponseEntity.ok(new PresignedUrlResponse(
                key, url, "GET", duration.getSeconds(), objectStorageService.getProviderName()
        ));
    }

    /**
     * Local pre-signed upload simulation endpoint (handles PUT when running in LOCAL storage mode).
     */
    @PutMapping("/presigned/upload")
    public ResponseEntity<Void> handleLocalPresignedUpload(
            @RequestParam String key,
            @RequestParam long expires,
            @RequestParam(required = false) String token,
            @RequestParam(required = false) String sig,
            HttpServletRequest request) {
        String effectiveToken = token != null && !token.isBlank() ? token : sig;
        if (!localStorageService.validateToken("UPLOAD", key, expires, effectiveToken)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid or expired pre-signed upload signature");
        }

        try (InputStream is = request.getInputStream()) {
            long contentLength = request.getContentLengthLong() > 0 ? request.getContentLengthLong() : 0L;
            objectStorageService.upload(key, is, contentLength, request.getContentType());
            return ResponseEntity.ok().build();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to write uploaded data: " + e.getMessage());
        }
    }

    public ResponseEntity<Void> handleLocalPresignedUpload(
            String key,
            long expires,
            String token,
            HttpServletRequest request) {
        return handleLocalPresignedUpload(key, expires, token, null, request);
    }

    /**
     * Local pre-signed download simulation endpoint (handles GET when running in LOCAL storage mode).
     */
    @GetMapping("/presigned/download")
    public ResponseEntity<Resource> handleLocalPresignedDownload(
            @RequestParam String key,
            @RequestParam long expires,
            @RequestParam(required = false) String token,
            @RequestParam(required = false) String sig) {
        String effectiveToken = token != null && !token.isBlank() ? token : sig;
        if (!localStorageService.validateToken("DOWNLOAD", key, expires, effectiveToken)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid or expired pre-signed download signature");
        }

        Resource resource = objectStorageService.loadAsResource(key);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + resource.getFilename() + "\"")
                .body(resource);
    }

    public ResponseEntity<Resource> handleLocalPresignedDownload(
            String key,
            long expires,
            String token) {
        return handleLocalPresignedDownload(key, expires, token, null);
    }

    /**
     * Public file streaming endpoint for public assets.
     */
    @GetMapping("/files/{*key}")
    public ResponseEntity<Resource> getPublicFile(@PathVariable String key) {
        if (!objectStorageService.exists(key)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found: " + key);
        }

        Resource resource = objectStorageService.loadAsResource(key);
        String contentType = determineContentType(key);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + resource.getFilename() + "\"")
                .body(resource);
    }

    private String determineContentType(String key) {
        String lower = key.toLowerCase();
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".m3u8")) return "application/vnd.apple.mpegurl";
        if (lower.endsWith(".ts")) return "video/MP2T";
        if (lower.endsWith(".mpd")) return "application/dash+xml";
        return "application/octet-stream";
    }
}
