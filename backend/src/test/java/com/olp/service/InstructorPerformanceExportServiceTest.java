package com.olp.service;

import com.olp.dto.PerformanceExportJobResponse;
import com.olp.dto.PerformanceExportRequest;
import com.olp.entity.Course;
import com.olp.entity.Exam;
import com.olp.entity.PerformanceExportLog;
import com.olp.entity.Quiz;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.EnrollmentRepository;
import com.olp.repository.ExamAttemptRepository;
import com.olp.repository.ExamRepository;
import com.olp.repository.PerformanceExportLogRepository;
import com.olp.repository.QuizAttemptRepository;
import com.olp.repository.QuizRepository;
import com.olp.repository.UserRepository;
import com.olp.service.PerformanceExportWorker.GeneratedExportArtifact;
import com.olp.service.storage.ObjectStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InstructorPerformanceExportServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseInstructorRepository courseInstructorRepository;
    @Mock private QuizRepository quizRepository;
    @Mock private ExamRepository examRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private ExamAttemptRepository examAttemptRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private PerformanceExportLogRepository exportLogRepository;
    @Mock private PerformanceExportWorker exportWorker;
    @Mock private ObjectStorageService objectStorageService;
    @Mock private UserRepository userRepository;

    private InstructorPerformanceExportService service;
    private User instructor;
    private User student;
    private User outsider;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new InstructorPerformanceExportService(
                courseRepository, courseInstructorRepository, quizRepository, examRepository,
                quizAttemptRepository, examAttemptRepository, enrollmentRepository,
                exportLogRepository, exportWorker, objectStorageService, userRepository
        );
        instructor = new User("Ada", "ada@olp.test", "hash", "instructor", "active");
        instructor.setId(1);
        student = new User("Sam", "sam@olp.test", "hash", "student", "active");
        student.setId(2);
        outsider = new User("Other", "other@olp.test", "hash", "instructor", "active");
        outsider.setId(3);
        course = new Course(instructor, "Systems", "Desc", (com.olp.entity.CourseStatus) null);
        course.setId(10);
    }

    @Test
    void resolveUserAndValidation_enforceAuthOwnershipFormatScopeAndDates() {
        assertThrows(InvalidCredentialsException.class, () -> service.resolveUser(null));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken(instructor, null)));
        when(userRepository.findByEmail("ada@olp.test")).thenReturn(Optional.of(instructor));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken("ada@olp.test", null)));

        assertThrows(InvalidCredentialsException.class, () -> service.requestExport(null, 10, null));
        assertThrows(IllegalArgumentException.class, () -> service.requestExport(instructor, null, null));
        assertThrows(AccessDeniedException.class, () -> service.requestExport(student, 10, null));

        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(10, 3)).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> service.requestExport(outsider, 10, null));

        PerformanceExportRequest badFmt = new PerformanceExportRequest();
        badFmt.setFormat("XLSX");
        assertThrows(IllegalArgumentException.class, () -> service.requestExport(instructor, 10, badFmt));

        PerformanceExportRequest badScope = new PerformanceExportRequest();
        badScope.setAssessmentType("HOMEWORK");
        assertThrows(IllegalArgumentException.class, () -> service.requestExport(instructor, 10, badScope));

        PerformanceExportRequest missingScopeForId = new PerformanceExportRequest();
        missingScopeForId.setAssessmentId(5);
        assertThrows(IllegalArgumentException.class, () -> service.requestExport(instructor, 10, missingScopeForId));

        // Cross-course quiz/exam assessmentId rejected
        Course foreignCourse = new Course(outsider, "Other", "Desc", (com.olp.entity.CourseStatus) null);
        foreignCourse.setId(99);
        Quiz foreignQuiz = new Quiz();
        foreignQuiz.setId(55);
        foreignQuiz.setCourse(foreignCourse);
        when(quizRepository.findById(55)).thenReturn(Optional.of(foreignQuiz));
        PerformanceExportRequest wrongQuizCourse = new PerformanceExportRequest();
        wrongQuizCourse.setAssessmentType("QUIZ");
        wrongQuizCourse.setAssessmentId(55);
        assertThrows(AccessDeniedException.class, () -> service.requestExport(instructor, 10, wrongQuizCourse));

        Exam foreignExam = new Exam();
        foreignExam.setId(66);
        foreignExam.setCourse(foreignCourse);
        when(examRepository.findById(66)).thenReturn(Optional.of(foreignExam));
        PerformanceExportRequest wrongExamCourse = new PerformanceExportRequest();
        wrongExamCourse.setAssessmentType("EXAM");
        wrongExamCourse.setAssessmentId(66);
        assertThrows(AccessDeniedException.class, () -> service.requestExport(instructor, 10, wrongExamCourse));

        PerformanceExportRequest badRange = new PerformanceExportRequest();
        badRange.setStartDate("2026-11-20");
        badRange.setEndDate("2026-11-10");
        assertThrows(IllegalArgumentException.class, () -> service.requestExport(instructor, 10, badRange));
    }

    @Test
    void executeOrQueueExport_routesSyncAndAsyncAndSupportsStatusDownloadAndLogs() {
        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(exportLogRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // Synchronous path
        when(quizAttemptRepository.countAttemptsForPerformanceExport(eq(10), isNull(), eq(true), any(), any())).thenReturn(5L);
        when(examAttemptRepository.countAttemptsForPerformanceExport(eq(10), isNull(), eq(true), any(), any())).thenReturn(2L);
        when(enrollmentRepository.countByCourseId(10)).thenReturn(10L);

        when(exportWorker.executeExportJob(any(), eq(instructor), eq(10))).thenAnswer(inv -> {
            PerformanceExportLog log = inv.getArgument(0);
            log.setStatus("COMPLETED");
            log.setFileName("report.csv");
            return new GeneratedExportArtifact("csv".getBytes(StandardCharsets.UTF_8), "text/csv; charset=UTF-8", log);
        });

        var syncPayload = service.executeOrQueueExport(instructor, 10, new PerformanceExportRequest());
        assertEquals("COMPLETED", syncPayload.job().getStatus());
        assertEquals("report.csv", syncPayload.fileName());
        assertEquals("csv", new String(syncPayload.bytes(), StandardCharsets.UTF_8));

        // Async path when estimatedRows >= 250 or forceAsync = true
        PerformanceExportRequest asyncReq = new PerformanceExportRequest();
        asyncReq.setFormat("pdf");
        asyncReq.setForceAsync(true);
        var asyncPayload = service.executeOrQueueExport(instructor, 10, asyncReq);
        assertNull(asyncPayload.bytes());
        assertEquals("ASYNC", asyncPayload.job().getExecutionMode());
        verify(exportWorker).processExportJobAsync(eq(asyncPayload.job().getJobId()), eq(10));

        // Download, status, and logs
        PerformanceExportLog completed = new PerformanceExportLog();
        completed.setJobId("job-1");
        completed.setCourse(course);
        completed.setRequestedBy(instructor);
        completed.setFormat("PDF");
        completed.setStatus("COMPLETED");
        completed.setStorageKey("exports/job-1.pdf");
        completed.setFileName("report.pdf");
        completed.setDownloadedCount(0);

        when(exportLogRepository.findByJobIdWithDetails("job-1")).thenReturn(Optional.of(completed));
        when(objectStorageService.loadAsResource("exports/job-1.pdf")).thenReturn(new ByteArrayResource(new byte[]{1, 2, 3}));

        PerformanceExportJobResponse status = service.getExportJobStatus(instructor, "job-1");
        assertEquals("job-1", status.getJobId());

        var download = service.downloadExportJob(instructor, "job-1");
        assertEquals("application/pdf", download.contentType());
        assertEquals("report.pdf", download.fileName());
        assertArrayEquals(new byte[]{1, 2, 3}, download.bytes());
        assertEquals(1, completed.getDownloadedCount());
        assertNotNull(completed.getLastDownloadedAt());

        completed.setStatus("PENDING");
        assertThrows(IllegalStateException.class, () -> service.downloadExportJob(instructor, "job-1"));
        assertThrows(IllegalArgumentException.class, () -> service.downloadExportJob(instructor, "  "));

        when(exportLogRepository.findByCourseIdOrderByRequestedAtDesc(10)).thenReturn(List.of(completed));
        assertEquals(1, service.getCourseExportLogs(instructor, 10).size());
    }
}
