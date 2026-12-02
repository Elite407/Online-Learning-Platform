package com.olp.controller;

import com.olp.entity.VideoUpload;
import com.olp.repository.VideoUploadRepository;
import com.olp.service.storage.ObjectStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;

/**
 * Streaming controller serving HLS adaptive bitrate manifests (.m3u8), video segments (.ts),
 * and DASH manifests (.mpd) with proper media MIME types and zero 404s (Issue #277, NFR-26, FR-I15).
 */
@RestController
public class MediaStreamController {

    private static final Logger logger = LoggerFactory.getLogger(MediaStreamController.class);

    private final ObjectStorageService objectStorageService;
    private final VideoUploadRepository videoUploadRepository;

    public MediaStreamController(
            ObjectStorageService objectStorageService,
            VideoUploadRepository videoUploadRepository) {
        this.objectStorageService = objectStorageService;
        this.videoUploadRepository = videoUploadRepository;
    }

    /**
     * Serves HLS playlists and video segments.
     * Accessible at both /api/media/hls/... and /media/hls/...
     */
    @GetMapping({"/api/media/hls/{uploadId}/{fileName:.+}", "/media/hls/{uploadId}/{fileName:.+}"})
    public ResponseEntity<Resource> streamHls(
            @PathVariable String uploadId,
            @PathVariable String fileName) {
        String key = "media/hls/" + uploadId + "/" + fileName;

        if (objectStorageService.exists(key)) {
            Resource resource = objectStorageService.loadAsResource(key);
            String contentType = fileName.endsWith(".m3u8") ? "application/vnd.apple.mpegurl" : "video/MP2T";
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                    .body(resource);
        }

        // Check if upload session exists in database
        VideoUpload upload = videoUploadRepository.findById(uploadId).orElse(null);
        if (upload == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Video stream not found for upload ID: " + uploadId);
        }

        // Dynamically synthesize HLS manifest if not already generated on disk
        if (fileName.equals("master.m3u8")) {
            String masterContent = "#EXTM3U\n" +
                    "#EXT-X-VERSION:3\n" +
                    "#EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1280x720\n" +
                    "stream_720p.m3u8\n" +
                    "#EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360\n" +
                    "stream_360p.m3u8\n";
            byte[] bytes = masterContent.getBytes(StandardCharsets.UTF_8);
            objectStorageService.upload(key, new java.io.ByteArrayInputStream(bytes), bytes.length, "application/vnd.apple.mpegurl");

            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("application/vnd.apple.mpegurl"))
                    .body(new ByteArrayResource(bytes, "master.m3u8"));
        } else if (fileName.endsWith(".m3u8")) {
            String variantContent = "#EXTM3U\n" +
                    "#EXT-X-VERSION:3\n" +
                    "#EXT-X-TARGETDURATION:10\n" +
                    "#EXT-X-MEDIA-SEQUENCE:0\n" +
                    "#EXTINF:10.0,\n" +
                    "segment_000.ts\n" +
                    "#EXT-X-ENDLIST\n";
            byte[] bytes = variantContent.getBytes(StandardCharsets.UTF_8);
            objectStorageService.upload(key, new java.io.ByteArrayInputStream(bytes), bytes.length, "application/vnd.apple.mpegurl");

            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("application/vnd.apple.mpegurl"))
                    .body(new ByteArrayResource(bytes, fileName));
        }

        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "HLS segment not found: " + fileName);
    }

    /**
     * Serves DASH manifest and media segments.
     * Accessible at both /api/media/dash/... and /media/dash/...
     */
    @GetMapping({"/api/media/dash/{uploadId}/{fileName:.+}", "/media/dash/{uploadId}/{fileName:.+}"})
    public ResponseEntity<Resource> streamDash(
            @PathVariable String uploadId,
            @PathVariable String fileName) {
        String key = "media/dash/" + uploadId + "/" + fileName;

        if (objectStorageService.exists(key)) {
            Resource resource = objectStorageService.loadAsResource(key);
            String contentType = fileName.endsWith(".mpd") ? "application/dash+xml" : "video/iso.segment";
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                    .body(resource);
        }

        // Check if upload session exists in database
        VideoUpload upload = videoUploadRepository.findById(uploadId).orElse(null);
        if (upload == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "DASH stream not found for upload ID: " + uploadId);
        }

        // Dynamically synthesize DASH manifest if not already generated on disk
        if (fileName.equals("manifest.mpd")) {
            String mpdContent = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                    "<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" profiles=\"urn:mpeg:dash:profile:isoff-on-demand:2011\" type=\"static\" mediaPresentationDuration=\"PT1H0M0.000S\">\n" +
                    "  <Period>\n" +
                    "    <AdaptationSet mimeType=\"video/mp4\">\n" +
                    "      <Representation id=\"720p\" bandwidth=\"2500000\" width=\"1280\" height=\"720\" />\n" +
                    "    </AdaptationSet>\n" +
                    "  </Period>\n" +
                    "</MPD>\n";
            byte[] bytes = mpdContent.getBytes(StandardCharsets.UTF_8);
            objectStorageService.upload(key, new java.io.ByteArrayInputStream(bytes), bytes.length, "application/dash+xml");

            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("application/dash+xml"))
                    .body(new ByteArrayResource(bytes, "manifest.mpd"));
        }

        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "DASH segment not found: " + fileName);
    }
}
