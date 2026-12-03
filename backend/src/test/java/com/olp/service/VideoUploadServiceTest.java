package com.olp.service;

import com.olp.dto.InitiateVideoUploadRequest;
import com.olp.dto.TranscoderWebhookRequest;
import com.olp.dto.VideoChunkResponse;
import com.olp.dto.VideoUploadResponse;
import com.olp.entity.*;
import com.olp.event.VideoProcessingStatusEvent;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.LessonRepository;
import com.olp.repository.UserRepository;
import com.olp.repository.VideoUploadRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VideoUploadServiceTest {

    @Mock
    private VideoUploadRepository videoUploadRepository;
    @Mock
    private LessonRepository lessonRepository;
    @Mock
    private CourseRepository courseRepository;
    @Mock
    private CourseInstructorRepository courseInstructorRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private VideoStorageService videoStorageService;
    @Mock
    private VideoTranscodeService videoTranscodeService;
    @Mock
    private ContentDeclarationService contentDeclarationService;
    @Mock
    private EmailService emailService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private VideoUploadService videoUploadService;

    private User instructor;
    private User coInstructor;
    private User otherInstructor;
    private User admin;
    private User student;
    private Course course;
    private CourseModule module;
    private CourseSection section;
    private Lesson videoLesson;
    private Lesson materialLesson;

    @BeforeEach
    void setUp() {
        instructor = new User("Dr. Chen", "chen@olp.com", "hash", "instructor");
        instructor.setId(10);

        coInstructor = new User("Dr. Co", "co@olp.com", "hash", "instructor");
        coInstructor.setId(11);

        otherInstructor = new User("Dr. Stranger", "stranger@olp.com", "hash", "instructor");
        otherInstructor.setId(12);

        admin = new User("Admin", "admin@olp.com", "hash", "admin");
        admin.setId(1);

        student = new User("Student", "student@olp.com", "hash", "student");
        student.setId(20);

        course = new Course();
        course.setId(100);
        course.setTitle("Web Systems");
        course.setInstructor(instructor);

        module = new CourseModule();
        module.setId(200);
        module.setCourse(course);

        section = new CourseSection();
        section.setId(300);
        section.setModule(module);

        videoLesson = new Lesson();
        videoLesson.setId(401);
        videoLesson.setTitle("HTTP Protocol Deep Dive");
        videoLesson.setLessonType(LessonType.VIDEO);
        videoLesson.setSection(section);

        materialLesson = new Lesson();
        materialLesson.setId(402);
        materialLesson.setTitle("HTTP Reference Sheet");
        materialLesson.setLessonType(LessonType.MATERIAL);
        materialLesson.setSection(section);
    }

    @Test
    void testInitiateUpload_Success_OwnerInstructor() throws IOException {
        InitiateVideoUploadRequest request = new InitiateVideoUploadRequest();
        request.setLessonId(401);
        request.setFilename("lecture1.mp4");
        request.setFileType("video/mp4");
        request.setTotalBytes(15728640L); // 15 MB
        request.setChunkSize(5242880L); // 5 MB -> 3 chunks

        when(lessonRepository.findById(401)).thenReturn(Optional.of(videoLesson));
        doNothing().when(contentDeclarationService).assertDeclared(401);
        doNothing().when(videoStorageService).initSession(anyString());
        when(videoUploadRepository.save(any(VideoUpload.class))).thenAnswer(i -> i.getArgument(0));

        VideoUploadResponse response = videoUploadService.initiateUpload(instructor, request);

        assertNotNull(response);
        assertNotNull(response.getUploadId());
        assertEquals(401, response.getLessonId());
        assertEquals(3, response.getTotalChunks());
        assertEquals(VideoUploadStatus.INITIATED, response.getStatus());
        verify(contentDeclarationService, times(1)).assertDeclared(401);
        verify(videoStorageService, times(1)).initSession(anyString());
        verify(videoUploadRepository, times(1)).save(any(VideoUpload.class));
    }

    @Test
    void testInitiateUpload_Success_CoInstructor() throws IOException {
        InitiateVideoUploadRequest request = new InitiateVideoUploadRequest();
        request.setLessonId(401);
        request.setFilename("lecture1.mp4");
        request.setFileType("video/mp4");
        request.setTotalBytes(10000000L);
        request.setChunkSize(5000000L);

        when(lessonRepository.findById(401)).thenReturn(Optional.of(videoLesson));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(100, 11)).thenReturn(true);
        doNothing().when(contentDeclarationService).assertDeclared(401);
        when(videoUploadRepository.save(any(VideoUpload.class))).thenAnswer(i -> i.getArgument(0));

        VideoUploadResponse response = videoUploadService.initiateUpload(coInstructor, request);
        assertNotNull(response);
        assertEquals(2, response.getTotalChunks());
    }

    @Test
    void testInitiateUpload_Success_Admin() throws IOException {
        InitiateVideoUploadRequest request = new InitiateVideoUploadRequest();
        request.setLessonId(401);
        request.setFilename("lecture1.mp4");
        request.setFileType("video/mp4");
        request.setTotalBytes(5000000L);
        request.setChunkSize(5000000L);

        when(lessonRepository.findById(401)).thenReturn(Optional.of(videoLesson));
        doNothing().when(contentDeclarationService).assertDeclared(401);
        when(videoUploadRepository.save(any(VideoUpload.class))).thenAnswer(i -> i.getArgument(0));

        VideoUploadResponse response = videoUploadService.initiateUpload(admin, request);
        assertNotNull(response);
        assertEquals(1, response.getTotalChunks());
    }

    @Test
    void testInitiateUpload_Fails_Unauthenticated() {
        InitiateVideoUploadRequest request = new InitiateVideoUploadRequest();
        request.setLessonId(401);
        assertThrows(AccessDeniedException.class, () -> videoUploadService.initiateUpload(null, request));
    }

    @Test
    void testInitiateUpload_Fails_Student() {
        InitiateVideoUploadRequest request = new InitiateVideoUploadRequest();
        request.setLessonId(401);
        assertThrows(AccessDeniedException.class, () -> videoUploadService.initiateUpload(student, request));
    }

    @Test
    void testInitiateUpload_Fails_UnauthorizedInstructor() {
        InitiateVideoUploadRequest request = new InitiateVideoUploadRequest();
        request.setLessonId(401);
        when(lessonRepository.findById(401)).thenReturn(Optional.of(videoLesson));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(100, 12)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> videoUploadService.initiateUpload(otherInstructor, request));
    }

    @Test
    void testInitiateUpload_Fails_LessonNotFound() {
        InitiateVideoUploadRequest request = new InitiateVideoUploadRequest();
        request.setLessonId(999);
        when(lessonRepository.findById(999)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> videoUploadService.initiateUpload(instructor, request));
    }

    @Test
    void testInitiateUpload_Fails_NonVideoLesson() {
        InitiateVideoUploadRequest request = new InitiateVideoUploadRequest();
        request.setLessonId(402);
        when(lessonRepository.findById(402)).thenReturn(Optional.of(materialLesson));

        assertThrows(IllegalArgumentException.class, () -> videoUploadService.initiateUpload(instructor, request));
    }

    @Test
    void testInitiateUpload_Fails_ContentDeclarationBlocked() {
        InitiateVideoUploadRequest request = new InitiateVideoUploadRequest();
        request.setLessonId(401);
        when(lessonRepository.findById(401)).thenReturn(Optional.of(videoLesson));
        doThrow(new IllegalStateException("Content upload blocked: No valid content ownership declaration found"))
                .when(contentDeclarationService).assertDeclared(401);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> videoUploadService.initiateUpload(instructor, request));
        assertTrue(ex.getMessage().contains("Content upload blocked"));
    }

    @Test
    void testUploadChunk_IntermediateChunk() throws IOException {
        VideoUpload upload = new VideoUpload("sess-1", videoLesson, instructor, "video.mp4", "video/mp4", 1500L, 500L,
                3);
        when(videoUploadRepository.findById("sess-1")).thenReturn(Optional.of(upload));
        when(videoStorageService.saveChunk(eq("sess-1"), eq(0), any(InputStream.class))).thenReturn(500L);
        when(videoStorageService.getUploadedChunkIndices("sess-1")).thenReturn(List.of(0));
        when(videoUploadRepository.save(any(VideoUpload.class))).thenAnswer(i -> i.getArgument(0));

        MockMultipartFile chunkFile = new MockMultipartFile("file", "chunk0.part", "application/octet-stream",
                new byte[500]);
        VideoChunkResponse response = videoUploadService.uploadChunk(instructor, "sess-1", 0, chunkFile);

        assertNotNull(response);
        assertEquals(0, response.getChunkIndex());
        assertEquals(500L, response.getReceivedBytes());
        assertEquals(VideoUploadStatus.UPLOADING, response.getStatus());
        assertFalse(response.isCompleted());
        assertEquals(1, response.getNextExpectedChunkIndex());
    }

    @Test
    void testUploadChunk_FinalChunkAssemblesAndTranscodes() throws IOException {
        VideoUpload upload = new VideoUpload("sess-1", videoLesson, instructor, "video.mp4", "video/mp4", 1000L, 500L,
                2);
        when(videoUploadRepository.findById("sess-1")).thenReturn(Optional.of(upload));
        when(videoStorageService.saveChunk(eq("sess-1"), eq(1), any(InputStream.class))).thenReturn(500L);
        when(videoStorageService.getUploadedChunkIndices("sess-1")).thenReturn(List.of(0, 1));
        when(videoStorageService.assembleChunks("sess-1", "video.mp4", 2))
                .thenReturn("/uploads/videos/sess-1_video.mp4");
        when(videoUploadRepository.save(any(VideoUpload.class))).thenAnswer(i -> i.getArgument(0));

        MockMultipartFile chunkFile = new MockMultipartFile("file", "chunk1.part", "application/octet-stream",
                new byte[500]);
        VideoChunkResponse response = videoUploadService.uploadChunk(instructor, "sess-1", 1, chunkFile);

        assertNotNull(response);
        assertTrue(response.isCompleted());
        assertEquals(VideoUploadStatus.COMPLETED, response.getStatus());
        assertEquals(1000L, response.getReceivedBytes());
        assertEquals(100.0, response.getProgressPercent());
        verify(videoStorageService, times(1)).assembleChunks("sess-1", "video.mp4", 2);
        verify(lessonRepository, times(1)).save(videoLesson);
        assertEquals("/uploads/videos/sess-1_video.mp4", videoLesson.getContentUrl());
        verify(videoTranscodeService, times(1)).enqueueTranscode("sess-1");
    }

    @Test
    void testUploadChunk_Fails_AlreadyCompleted() {
        VideoUpload upload = new VideoUpload("sess-1", videoLesson, instructor, "video.mp4", "video/mp4", 1000L, 500L,
                2);
        upload.setStatus(VideoUploadStatus.COMPLETED);
        when(videoUploadRepository.findById("sess-1")).thenReturn(Optional.of(upload));

        MockMultipartFile chunkFile = new MockMultipartFile("file", "chunk0.part", "application/octet-stream",
                new byte[500]);
        assertThrows(IllegalStateException.class,
                () -> videoUploadService.uploadChunk(instructor, "sess-1", 0, chunkFile));
    }

    @Test
    void testUploadChunk_Fails_InvalidChunkIndex() {
        VideoUpload upload = new VideoUpload("sess-1", videoLesson, instructor, "video.mp4", "video/mp4", 1000L, 500L,
                2);
        when(videoUploadRepository.findById("sess-1")).thenReturn(Optional.of(upload));

        MockMultipartFile chunkFile = new MockMultipartFile("file", "chunk0.part", "application/octet-stream",
                new byte[500]);
        assertThrows(IllegalArgumentException.class,
                () -> videoUploadService.uploadChunk(instructor, "sess-1", 5, chunkFile));
    }

    @Test
    void testUploadChunk_Fails_EmptyFile() {
        VideoUpload upload = new VideoUpload("sess-1", videoLesson, instructor, "video.mp4", "video/mp4", 1000L, 500L,
                2);
        when(videoUploadRepository.findById("sess-1")).thenReturn(Optional.of(upload));

        MockMultipartFile emptyFile = new MockMultipartFile("file", "chunk0.part", "application/octet-stream",
                new byte[0]);
        assertThrows(IllegalArgumentException.class,
                () -> videoUploadService.uploadChunk(instructor, "sess-1", 0, emptyFile));
    }

    @Test
    void testResumeUpload_Success() {
        VideoUpload upload = new VideoUpload("sess-1", videoLesson, instructor, "video.mp4", "video/mp4", 1500L, 500L,
                3);
        upload.setReceivedBytes(500L);
        upload.setStatus(VideoUploadStatus.UPLOADING);

        when(videoUploadRepository.findById("sess-1")).thenReturn(Optional.of(upload));
        when(videoStorageService.getUploadedChunkIndices("sess-1")).thenReturn(List.of(0));

        VideoChunkResponse response = videoUploadService.resumeUpload(instructor, "sess-1");
        assertNotNull(response);
        assertEquals(1, response.getNextExpectedChunkIndex());
        assertFalse(response.isCompleted());
    }

    @Test
    void testGetUploadStatus_Success() {
        VideoUpload upload = new VideoUpload("sess-1", videoLesson, instructor, "video.mp4", "video/mp4", 1500L, 500L,
                3);
        upload.setReceivedBytes(1000L);
        upload.setStatus(VideoUploadStatus.UPLOADING);

        when(videoUploadRepository.findById("sess-1")).thenReturn(Optional.of(upload));

        VideoUploadResponse response = videoUploadService.getUploadStatus(instructor, "sess-1");
        assertNotNull(response);
        assertEquals("sess-1", response.getUploadId());
        assertEquals(VideoUploadStatus.UPLOADING, response.getStatus());
        assertEquals(66.67, response.getProgressPercent());
    }

    @Test
    void testGetVideoByLesson_Success() {
        VideoUpload upload = new VideoUpload("sess-1", videoLesson, instructor, "video.mp4", "video/mp4", 1500L, 500L,
                3);
        when(lessonRepository.findById(401)).thenReturn(Optional.of(videoLesson));
        when(videoUploadRepository.findFirstByLessonIdOrderByCreatedAtDesc(401)).thenReturn(Optional.of(upload));

        VideoUploadResponse response = videoUploadService.getVideoByLesson(instructor, 401);
        assertNotNull(response);
        assertEquals("sess-1", response.getUploadId());
    }

    @Test
    void testGetVideoByLesson_NotFound() {
        when(lessonRepository.findById(401)).thenReturn(Optional.of(videoLesson));
        when(videoUploadRepository.findFirstByLessonIdOrderByCreatedAtDesc(401)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> videoUploadService.getVideoByLesson(instructor, 401));
    }

    @Test
    void testResolveUser_PrincipalIsUser() {
        Authentication auth = new UsernamePasswordAuthenticationToken(instructor, null);
        User resolved = videoUploadService.resolveUser(auth);
        assertEquals(instructor, resolved);
    }

    @Test
    void testResolveUser_PrincipalIsString_FindsByEmail() {
        Authentication auth = new UsernamePasswordAuthenticationToken("chen@olp.com", null);
        when(userRepository.findByEmail("chen@olp.com")).thenReturn(Optional.of(instructor));

        User resolved = videoUploadService.resolveUser(auth);
        assertEquals(instructor, resolved);
    }

    @Test
    void testProcessTranscoderWebhook_Success_TransitionsToReady_NotifiesInstructor() {
        videoUploadService.setWebhookSecret("test-secret-123");
        VideoUpload upload = new VideoUpload("sess-1", videoLesson, instructor, "video.mp4", "video/mp4", 1500L, 500L, 3);
        upload.setStatus(VideoUploadStatus.TRANSCODING);

        when(videoUploadRepository.findById("sess-1")).thenReturn(Optional.of(upload));
        when(videoUploadRepository.save(any(VideoUpload.class))).thenAnswer(i -> i.getArgument(0));

        TranscoderWebhookRequest request = new TranscoderWebhookRequest(
                "sess-1",
                VideoUploadStatus.READY,
                "/media/hls/sess-1/master.m3u8",
                "/media/dash/sess-1/manifest.mpd",
                null
        );

        VideoUploadResponse response = videoUploadService.processTranscoderWebhook("test-secret-123", request);

        assertNotNull(response);
        assertEquals(VideoUploadStatus.READY, response.getStatus());
        assertEquals("READY", response.getStatusBadge());
        assertEquals("/media/hls/sess-1/master.m3u8", response.getHlsUrl());
        assertEquals("/media/dash/sess-1/manifest.mpd", response.getDashUrl());
        assertEquals("/media/hls/sess-1/master.m3u8", videoLesson.getContentUrl());

        verify(emailService, times(1)).sendVideoProcessingStatusEmail(
                eq(instructor.getEmail()), eq(instructor.getName()), eq("video.mp4"), eq(videoLesson.getTitle()), eq("READY"), isNull());
        verify(eventPublisher, times(1)).publishEvent(any(VideoProcessingStatusEvent.class));
    }

    @Test
    void testProcessTranscoderWebhook_Success_TransitionsToFailed_NotifiesInstructor() {
        videoUploadService.setWebhookSecret("test-secret-123");
        VideoUpload upload = new VideoUpload("sess-1", videoLesson, instructor, "video.mp4", "video/mp4", 1500L, 500L, 3);
        upload.setStatus(VideoUploadStatus.TRANSCODING);

        when(videoUploadRepository.findById("sess-1")).thenReturn(Optional.of(upload));
        when(videoUploadRepository.save(any(VideoUpload.class))).thenAnswer(i -> i.getArgument(0));

        TranscoderWebhookRequest request = new TranscoderWebhookRequest(
                "sess-1",
                VideoUploadStatus.FAILED,
                null,
                null,
                "Codec unsupported: av1"
        );

        VideoUploadResponse response = videoUploadService.processTranscoderWebhook("test-secret-123", request);

        assertNotNull(response);
        assertEquals(VideoUploadStatus.FAILED, response.getStatus());
        assertEquals("FAILED", response.getStatusBadge());
        assertEquals("Codec unsupported: av1", response.getFailureReason());

        verify(emailService, times(1)).sendVideoProcessingStatusEmail(
                eq(instructor.getEmail()), eq(instructor.getName()), eq("video.mp4"), eq(videoLesson.getTitle()), eq("FAILED"), eq("Codec unsupported: av1"));
        verify(eventPublisher, times(1)).publishEvent(any(VideoProcessingStatusEvent.class));
    }

    @Test
    void testProcessTranscoderWebhook_Idempotent_ReturnsExistingWithoutReNotifying() {
        videoUploadService.setWebhookSecret("test-secret-123");
        VideoUpload upload = new VideoUpload("sess-1", videoLesson, instructor, "video.mp4", "video/mp4", 1500L, 500L, 3);
        upload.setStatus(VideoUploadStatus.READY);
        upload.setHlsUrl("/media/hls/sess-1/master.m3u8");

        when(videoUploadRepository.findById("sess-1")).thenReturn(Optional.of(upload));

        TranscoderWebhookRequest request = new TranscoderWebhookRequest(
                "sess-1",
                VideoUploadStatus.READY,
                "/media/hls/sess-1/master.m3u8",
                null,
                null
        );

        VideoUploadResponse response = videoUploadService.processTranscoderWebhook("test-secret-123", request);

        assertNotNull(response);
        assertEquals(VideoUploadStatus.READY, response.getStatus());
        assertEquals("READY", response.getStatusBadge());
        verify(emailService, never()).sendVideoProcessingStatusEmail(anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
        verify(videoUploadRepository, never()).save(any());
    }

    @Test
    void testProcessTranscoderWebhook_RejectsJumpFromFailedToReadyWithoutReupload() {
        videoUploadService.setWebhookSecret("test-secret-123");
        VideoUpload upload = new VideoUpload("sess-1", videoLesson, instructor, "video.mp4", "video/mp4", 1500L, 500L, 3);
        upload.setStatus(VideoUploadStatus.FAILED);
        upload.setFailureReason("Initial transcode crashed");

        when(videoUploadRepository.findById("sess-1")).thenReturn(Optional.of(upload));

        TranscoderWebhookRequest request = new TranscoderWebhookRequest(
                "sess-1",
                VideoUploadStatus.READY,
                "/media/hls/sess-1/master.m3u8",
                null,
                null
        );

        IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                videoUploadService.processTranscoderWebhook("test-secret-123", request));

        assertTrue(ex.getMessage().contains("cannot transition upload from FAILED to READY"));
        verify(videoUploadRepository, never()).save(any());
    }

    @Test
    void testProcessTranscoderWebhook_Fails_InvalidSecret() {
        videoUploadService.setWebhookSecret("test-secret-123");
        TranscoderWebhookRequest request = new TranscoderWebhookRequest(
                "sess-1", VideoUploadStatus.READY, null, null, null);

        assertThrows(AccessDeniedException.class, () ->
                videoUploadService.processTranscoderWebhook("wrong-secret", request));
        assertThrows(AccessDeniedException.class, () ->
                videoUploadService.processTranscoderWebhook(null, request));
    }

    @Test
    void testProcessTranscoderWebhook_Fails_NotFound() {
        videoUploadService.setWebhookSecret("test-secret-123");
        when(videoUploadRepository.findById("unknown-id")).thenReturn(Optional.empty());

        TranscoderWebhookRequest request = new TranscoderWebhookRequest(
                "unknown-id", VideoUploadStatus.READY, null, null, null);

        assertThrows(ResourceNotFoundException.class, () ->
                videoUploadService.processTranscoderWebhook("test-secret-123", request));
    }

    @Test
    void testRetryUploadAfterFailure_Success_CreatesFreshJob() throws IOException {
        VideoUpload failedUpload = new VideoUpload("sess-old", videoLesson, instructor, "video.mp4", "video/mp4", 1500L, 500L, 3);
        failedUpload.setStatus(VideoUploadStatus.FAILED);
        failedUpload.setFailureReason("Encoding error");

        when(videoUploadRepository.findById("sess-old")).thenReturn(Optional.of(failedUpload));
        when(lessonRepository.findById(401)).thenReturn(Optional.of(videoLesson));
        doNothing().when(contentDeclarationService).assertDeclared(401);
        doNothing().when(videoStorageService).initSession(anyString());
        when(videoUploadRepository.save(any(VideoUpload.class))).thenAnswer(i -> i.getArgument(0));

        VideoUploadResponse freshResponse = videoUploadService.retryUploadAfterFailure(instructor, "sess-old", null);

        assertNotNull(freshResponse);
        assertNotEquals("sess-old", freshResponse.getUploadId(), "Re-upload MUST create a fresh upload ID");
        assertEquals(VideoUploadStatus.INITIATED, freshResponse.getStatus());
        assertEquals("UPLOADING", freshResponse.getStatusBadge());
        assertEquals(401, freshResponse.getLessonId());
        verify(videoStorageService, times(1)).initSession(anyString());
    }

    @Test
    void testRetryUploadAfterFailure_Fails_WhenUploadNotFailedOrCancelled() {
        VideoUpload activeUpload = new VideoUpload("sess-active", videoLesson, instructor, "video.mp4", "video/mp4", 1500L, 500L, 3);
        activeUpload.setStatus(VideoUploadStatus.TRANSCODING);

        when(videoUploadRepository.findById("sess-active")).thenReturn(Optional.of(activeUpload));

        IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                videoUploadService.retryUploadAfterFailure(instructor, "sess-active", null));

        assertTrue(ex.getMessage().contains("Only failed or cancelled uploads can be re-uploaded"));
        verify(videoUploadRepository, never()).save(any());
    }

    @Test
    void testUploadChunkAssemblySuccessAndFailureResumeStatusAndRetryDefaults_KillsMutants() throws IOException {
        // Upload completion path -> assembleChunks succeeds, lesson URL updated, transcoding enqueued
        VideoUpload upload = new VideoUpload("sess-complete", videoLesson, instructor, "lecture.mp4", "video/mp4", 1000L, 500L, 2);
        upload.setStatus(VideoUploadStatus.UPLOADING);
        MockMultipartFile chunk1 = new MockMultipartFile("file", "c1", "application/octet-stream", "chunk1data".getBytes());
        when(videoUploadRepository.findById("sess-complete")).thenReturn(Optional.of(upload));
        when(videoStorageService.saveChunk(eq("sess-complete"), eq(1), any(InputStream.class))).thenReturn(10L);
        when(videoStorageService.getUploadedChunkIndices("sess-complete")).thenReturn(List.of(0, 1));
        when(videoStorageService.assembleChunks("sess-complete", "lecture.mp4", 2)).thenReturn("/videos/sess-complete/lecture.mp4");
        when(videoUploadRepository.save(any(VideoUpload.class))).thenAnswer(i -> i.getArgument(0));

        VideoChunkResponse done = videoUploadService.uploadChunk(instructor, "sess-complete", 1, chunk1);
        assertTrue(done.isCompleted());
        assertEquals(VideoUploadStatus.COMPLETED, done.getStatus());
        assertEquals(100.0, done.getProgressPercent(), 0.01);
        assertEquals(2, done.getNextExpectedChunkIndex());
        assertEquals(1000L, done.getReceivedBytes());
        assertEquals("/videos/sess-complete/lecture.mp4", upload.getStoragePath());
        assertEquals("/videos/sess-complete/lecture.mp4", videoLesson.getContentUrl());
        verify(lessonRepository).save(videoLesson);
        verify(videoTranscodeService).enqueueTranscode("sess-complete");

        // Chunk index boundaries (< 0 and >= totalChunks) + empty file + completed state error
        assertThrows(IllegalStateException.class, () -> videoUploadService.uploadChunk(instructor, "sess-complete", 0, chunk1));
        VideoUpload inProg = new VideoUpload("sess-prog", videoLesson, instructor, "v.mp4", "video/mp4", 1000L, 500L, 2);
        inProg.setStatus(VideoUploadStatus.UPLOADING);
        when(videoUploadRepository.findById("sess-prog")).thenReturn(Optional.of(inProg));
        assertThrows(IllegalArgumentException.class, () -> videoUploadService.uploadChunk(instructor, "sess-prog", -1, chunk1));
        assertThrows(IllegalArgumentException.class, () -> videoUploadService.uploadChunk(instructor, "sess-prog", 2, chunk1));
        MockMultipartFile emptyChunk = new MockMultipartFile("file", "c0", "application/octet-stream", new byte[0]);
        assertThrows(IllegalArgumentException.class, () -> videoUploadService.uploadChunk(instructor, "sess-prog", 0, emptyChunk));

        // Assembly IOException -> sets FAILED & failureReason
        VideoUpload failAssemble = new VideoUpload("sess-iofail", videoLesson, instructor, "v.mp4", "video/mp4", 500L, 500L, 1);
        failAssemble.setStatus(VideoUploadStatus.UPLOADING);
        when(videoUploadRepository.findById("sess-iofail")).thenReturn(Optional.of(failAssemble));
        when(videoStorageService.saveChunk(eq("sess-iofail"), eq(0), any(InputStream.class))).thenReturn(10L);
        when(videoStorageService.getUploadedChunkIndices("sess-iofail")).thenReturn(List.of(0));
        when(videoStorageService.assembleChunks("sess-iofail", "v.mp4", 1)).thenThrow(new IOException("disk full"));

        VideoChunkResponse failResp = videoUploadService.uploadChunk(instructor, "sess-iofail", 0, chunk1);
        assertEquals(VideoUploadStatus.FAILED, failResp.getStatus());
        assertTrue(failAssemble.getFailureReason().contains("disk full"));

        // resumeUpload with missing chunk gap [0, 2] of 3 -> nextExpected=1
        VideoUpload resumeUp = new VideoUpload("sess-resume", videoLesson, instructor, "r.mp4", "video/mp4", 1500L, 500L, 3);
        resumeUp.setStatus(VideoUploadStatus.UPLOADING);
        resumeUp.setReceivedBytes(1000L);
        when(videoUploadRepository.findById("sess-resume")).thenReturn(Optional.of(resumeUp));
        when(videoStorageService.getUploadedChunkIndices("sess-resume")).thenReturn(List.of(0, 2));
        VideoChunkResponse resumeResp = videoUploadService.resumeUpload(instructor, "sess-resume");
        assertEquals(1, resumeResp.getNextExpectedChunkIndex());
        assertEquals(0, resumeResp.getChunkIndex());
        assertFalse(resumeResp.isCompleted());
        assertEquals(66.67, resumeResp.getProgressPercent(), 0.01);

        // getUploadStatus & getVideoByLesson authorization + success
        assertThrows(AccessDeniedException.class, () -> videoUploadService.getUploadStatus(otherInstructor, "sess-resume"));
        assertEquals("sess-resume", videoUploadService.getUploadStatus(admin, "sess-resume").getUploadId());
        when(lessonRepository.findById(401)).thenReturn(Optional.of(videoLesson));
        when(videoUploadRepository.findFirstByLessonIdOrderByCreatedAtDesc(401)).thenReturn(Optional.of(resumeUp));
        assertThrows(AccessDeniedException.class, () -> videoUploadService.getVideoByLesson(otherInstructor, 401));
        assertEquals("sess-resume", videoUploadService.getVideoByLesson(instructor, 401).getUploadId());
    }
}
