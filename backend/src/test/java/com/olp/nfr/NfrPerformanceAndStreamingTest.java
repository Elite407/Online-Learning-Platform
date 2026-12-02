package com.olp.nfr;

import com.olp.controller.MediaStreamController;
import com.olp.dto.PublicCourseResponse;
import com.olp.entity.Course;
import com.olp.entity.CourseStatus;
import com.olp.entity.Lesson;
import com.olp.entity.User;
import com.olp.entity.VideoUpload;
import com.olp.repository.*;
import com.olp.service.CourseCatalogService;
import com.olp.service.storage.ObjectStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

/**
 * NFR-01, NFR-02, NFR-06, NFR-26:
 * Performance, concurrency, and adaptive bitrate streaming (HLS/DASH) verification.
 */
@ExtendWith(MockitoExtension.class)
class NfrPerformanceAndStreamingTest {

    @Mock private ObjectStorageService objectStorageService;
    @Mock private VideoUploadRepository videoUploadRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private LectureRepository lectureRepository;
    @Mock private ReviewRepository reviewRepository;
    @Mock private BookmarkRepository bookmarkRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private UserRepository userRepository;

    private MediaStreamController mediaStreamController;
    private CourseCatalogService courseCatalogService;
    private VideoUpload sampleUpload;

    @BeforeEach
    void setUp() {
        mediaStreamController = new MediaStreamController(objectStorageService, videoUploadRepository);
        courseCatalogService = new CourseCatalogService(
                courseRepository, lectureRepository, reviewRepository,
                bookmarkRepository, enrollmentRepository, userRepository);

        User instructor = new User("Dr. Ada", "ada@olp.com", "hash", "instructor");
        instructor.setId(10);
        Lesson lesson = new Lesson();
        lesson.setId(50);
        sampleUpload = new VideoUpload("vid-nfr-1", lesson, instructor, "intro.mp4", "video/mp4", 2048L, 1024L, 2);
    }

    @Test
    void nfr01AndNfr26_hlsMasterPlaylistContainsAdaptiveBitrateVariantsWithinLatencyTarget() throws Exception {
        String key = "media/hls/vid-nfr-1/master.m3u8";
        when(objectStorageService.exists(key)).thenReturn(false);
        when(videoUploadRepository.findById("vid-nfr-1")).thenReturn(Optional.of(sampleUpload));

        long startNs = System.nanoTime();
        ResponseEntity<Resource> response = mediaStreamController.streamHls("vid-nfr-1", "master.m3u8");
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("application/vnd.apple.mpegurl", response.getHeaders().getContentType().toString());
        assertTrue(elapsedMs < 3000, "HLS manifest must respond within 3000ms (NFR-01), took " + elapsedMs + "ms");

        String body = new String(response.getBody().getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(body.contains("#EXTM3U"));
        assertTrue(body.contains("BANDWIDTH=2500000"));
        assertTrue(body.contains("BANDWIDTH=800000"));
    }

    @Test
    void nfr06_concurrentHlsStreamRequestsSucceedWithoutErrors() throws Exception {
        String key = "media/hls/vid-nfr-1/master.m3u8";
        byte[] manifest = "#EXTM3U\n#EXT-X-VERSION:3\n".getBytes(StandardCharsets.UTF_8);
        when(objectStorageService.exists(key)).thenReturn(true);
        when(objectStorageService.loadAsResource(key)).thenAnswer(inv -> new ByteArrayResource(manifest));

        int threads = 32;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                tasks.add(() -> mediaStreamController.streamHls("vid-nfr-1", "master.m3u8").getStatusCode().value());
            }
            List<Future<Integer>> results = pool.invokeAll(tasks);
            for (Future<Integer> f : results) {
                assertEquals(200, f.get());
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void nfr02_catalogPaginatedSearchRespondsWithinTwoSeconds() {
        User instructor = new User("Prof. Lin", "lin@olp.com", "hash", "instructor");
        instructor.setId(2);
        List<Course> courses = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Course c = new Course();
            c.setTitle("Java NFR Course " + i);
            c.setDescription("Desc");
            c.setInstructor(instructor);
            c.setId(i + 1);
            c.setStatus(CourseStatus.PUBLISHED);
            courses.add(c);
        }
        PageRequest pageable = PageRequest.of(0, 20);
        when(courseRepository.findPublishedCourses(eq("Java"), eq(pageable)))
                .thenReturn(new PageImpl<>(courses, pageable, 10_000));

        long startNs = System.nanoTime();
        Page<PublicCourseResponse> page = courseCatalogService.getPublishedCourses("Java", null, pageable);
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;

        assertEquals(20, page.getContent().size());
        assertEquals(10_000, page.getTotalElements());
        assertTrue(elapsedMs < 2000, "Catalog search must complete within 2000ms (NFR-02), took " + elapsedMs + "ms");
    }
}
