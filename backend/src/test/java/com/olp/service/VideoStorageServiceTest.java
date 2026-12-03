package com.olp.service;

import com.olp.service.storage.ObjectStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VideoStorageServiceTest {

    @TempDir
    Path tempDir;

    @Mock
    private ObjectStorageService objectStorageService;

    @Test
    void sessionChunkListingAssemblyAndCleanup_workEndToEnd() throws IOException {
        VideoStorageService storage = new VideoStorageService(tempDir.toString(), objectStorageService);

        assertTrue(storage.getUploadedChunkIndices("missing").isEmpty());

        storage.initSession("up-1");
        assertTrue(Files.isDirectory(tempDir.resolve("videos").resolve("temp").resolve("up-1")));

        long s1 = storage.saveChunk("up-1", 1, new ByteArrayInputStream("WORLD".getBytes(StandardCharsets.UTF_8)));
        long s0 = storage.saveChunk("up-1", 0, new ByteArrayInputStream("HELLO ".getBytes(StandardCharsets.UTF_8)));
        assertEquals(5L, s1);
        assertEquals(6L, s0);

        // Non-numeric chunk name ignored cleanly during listing
        Path badChunk = tempDir.resolve("videos").resolve("temp").resolve("up-1").resolve("chunk_bad.part");
        Files.writeString(badChunk, "ignore");

        List<Integer> indices = storage.getUploadedChunkIndices("up-1");
        assertEquals(List.of(0, 1), indices);
        Files.deleteIfExists(badChunk);

        // Missing chunk throws IllegalStateException before assembly completes
        assertThrows(IllegalStateException.class, () -> storage.assembleChunks("up-1", "my video!.mp4", 3));

        // Successful assembly writes combined file, cleans temp dir, and uploads to object storage
        String assembledPath = storage.assembleChunks("up-1", "my video!.mp4", 2);
        assertTrue(assembledPath.endsWith("up-1_my_video_.mp4"));
        assertFalse(assembledPath.contains("\\"));
        assertEquals("HELLO WORLD", Files.readString(Path.of(assembledPath)));
        assertFalse(Files.exists(tempDir.resolve("videos").resolve("temp").resolve("up-1")));

        verify(objectStorageService).upload(eq("videos/up-1_my_video_.mp4"), any(InputStream.class), eq(11L), eq("video/mp4"));

        // ObjectStorage upload failure does not fail assembly; 1-arg constructor works without ObjectStorageService
        storage.initSession("up-2");
        storage.saveChunk("up-2", 0, new ByteArrayInputStream("ABC".getBytes(StandardCharsets.UTF_8)));
        doThrow(new RuntimeException("S3 down")).when(objectStorageService).upload(anyString(), any(), anyLong(), anyString());
        String secondPath = storage.assembleChunks("up-2", "clip.mp4", 1);
        assertEquals("ABC", Files.readString(Path.of(secondPath)));

        VideoStorageService localOnly = new VideoStorageService(tempDir.toString());
        localOnly.initSession("up-3");
        localOnly.saveChunk("up-3", 0, new ByteArrayInputStream("LOCAL".getBytes(StandardCharsets.UTF_8)));
        assertEquals("LOCAL", Files.readString(Path.of(localOnly.assembleChunks("up-3", "local.mp4", 1))));
    }
}
