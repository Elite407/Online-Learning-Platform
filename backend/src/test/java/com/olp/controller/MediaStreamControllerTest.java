package com.olp.controller;

import com.olp.entity.Lesson;
import com.olp.entity.User;
import com.olp.entity.VideoUpload;
import com.olp.repository.VideoUploadRepository;
import com.olp.service.storage.ObjectStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MediaStreamControllerTest {

    @Mock
    private ObjectStorageService objectStorageService;

    @Mock
    private VideoUploadRepository videoUploadRepository;

    @InjectMocks
    private MediaStreamController mediaStreamController;

    private VideoUpload upload;

    @BeforeEach
    void setUp() {
        User uploader = new User("Instructor", "instructor@olp.com", "pass", "instructor");
        uploader.setId(5);
        Lesson lesson = new Lesson();
        lesson.setId(101);

        upload = new VideoUpload("upload-123", lesson, uploader, "lecture.mp4", "video/mp4", 1024L, 512L, 2);
    }

    @Test
    void testStreamHls_FileExistsInStorage_ReturnsStoredResource() {
        String key = "media/hls/upload-123/master.m3u8";
        when(objectStorageService.exists(key)).thenReturn(true);
        when(objectStorageService.loadAsResource(key))
                .thenReturn(new ByteArrayResource("#EXTM3U".getBytes(StandardCharsets.UTF_8)));

        ResponseEntity<?> response = mediaStreamController.streamHls("upload-123", "master.m3u8");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("application/vnd.apple.mpegurl", response.getHeaders().getContentType().toString());
        verify(videoUploadRepository, never()).findById(any());
    }

    @Test
    void testStreamHls_FileNotInStorage_SynthesizesMasterPlaylist() {
        String key = "media/hls/upload-123/master.m3u8";
        when(objectStorageService.exists(key)).thenReturn(false);
        when(videoUploadRepository.findById("upload-123")).thenReturn(Optional.of(upload));

        ResponseEntity<?> response = mediaStreamController.streamHls("upload-123", "master.m3u8");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("application/vnd.apple.mpegurl", response.getHeaders().getContentType().toString());
        assertNotNull(response.getBody());
        verify(objectStorageService, times(1)).upload(eq(key), any(), anyLong(), eq("application/vnd.apple.mpegurl"));
    }

    @Test
    void testStreamHls_FileNotInStorage_SynthesizesVariantPlaylist() {
        String key = "media/hls/upload-123/stream_720p.m3u8";
        when(objectStorageService.exists(key)).thenReturn(false);
        when(videoUploadRepository.findById("upload-123")).thenReturn(Optional.of(upload));

        ResponseEntity<?> response = mediaStreamController.streamHls("upload-123", "stream_720p.m3u8");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("application/vnd.apple.mpegurl", response.getHeaders().getContentType().toString());
        verify(objectStorageService, times(1)).upload(eq(key), any(), anyLong(), eq("application/vnd.apple.mpegurl"));
    }

    @Test
    void testStreamHls_UploadNotFound_Throws404() {
        when(objectStorageService.exists("media/hls/unknown/master.m3u8")).thenReturn(false);
        when(videoUploadRepository.findById("unknown")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                mediaStreamController.streamHls("unknown", "master.m3u8"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void testStreamDash_FileNotInStorage_SynthesizesManifest() {
        String key = "media/dash/upload-123/manifest.mpd";
        when(objectStorageService.exists(key)).thenReturn(false);
        when(videoUploadRepository.findById("upload-123")).thenReturn(Optional.of(upload));

        ResponseEntity<?> response = mediaStreamController.streamDash("upload-123", "manifest.mpd");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("application/dash+xml", response.getHeaders().getContentType().toString());
        verify(objectStorageService, times(1)).upload(eq(key), any(), anyLong(), eq("application/dash+xml"));
    }
}
