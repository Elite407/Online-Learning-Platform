package com.olp.service;

import com.olp.dto.CourseRosterSummaryResponse;
import com.olp.dto.MissedTopicsAnalyticsResponse;
import com.olp.entity.Course;
import com.olp.entity.Exam;
import com.olp.entity.ExamAttempt;
import com.olp.entity.PerformanceExportLog;
import com.olp.entity.Quiz;
import com.olp.entity.QuizAttempt;
import com.olp.entity.QuizAttemptStatus;
import com.olp.entity.User;
import com.olp.repository.ExamAttemptRepository;
import com.olp.repository.PerformanceExportLogRepository;
import com.olp.repository.QuizAttemptRepository;
import com.olp.service.PerformanceExportWorker.GeneratedExportArtifact;
import com.olp.service.storage.ObjectStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PerformanceExportWorkerTest {

    @Mock private PerformanceExportLogRepository exportLogRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private ExamAttemptRepository examAttemptRepository;
    @Mock private InstructorRosterService instructorRosterService;
    @Mock private InstructorMissedTopicsService instructorMissedTopicsService;
    @Mock private PerformanceReportRenderer reportRenderer;
    @Mock private ObjectStorageService objectStorageService;
    @Mock private NotificationService notificationService;

    private PerformanceExportWorker worker;
    private User instructor;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        worker = new PerformanceExportWorker(
                exportLogRepository, quizAttemptRepository, examAttemptRepository,
                instructorRosterService, instructorMissedTopicsService,
                reportRenderer, objectStorageService, notificationService
        );
        instructor = new User("Ada", "ada@olp.test", "hash", "instructor");
        instructor.setId(1);
        student = new User("Sam", "sam@olp.test", "hash", "student");
        student.setId(2);
        course = new Course(instructor, "Systems", "Desc", (com.olp.entity.CourseStatus) null);
        course.setId(10);
    }

    private PerformanceExportLog exportLog(String jobId, String format, String scope) {
        PerformanceExportLog log = new PerformanceExportLog();
        log.setJobId(jobId);
        log.setCourse(course);
        log.setRequestedBy(instructor);
        log.setFormat(format);
        log.setAssessmentType(scope);
        log.setPublishedOnly(true);
        log.setIncludeCompletionMetrics(true);
        log.setIncludeMissedTopics(true);
        return log;
    }

    @Test
    void executeExportJob_collectsQuizAndExamAttemptsUploadsPdfAndRecordsChecksum() {
        PerformanceExportLog log = exportLog("job-pdf-1", "PDF", "ALL");

        Quiz quiz = new Quiz();
        quiz.setId(101);
        quiz.setTitle("Q1");
        quiz.setTotalMarks(new BigDecimal("100"));
        quiz.setPassingMarks(new BigDecimal("40"));
        QuizAttempt qaPass = new QuizAttempt();
        qaPass.setQuiz(quiz);
        qaPass.setStudent(student);
        qaPass.setAttemptNumber(1);
        qaPass.setObtainedMarks(new BigDecimal("80"));
        qaPass.setStatus(QuizAttemptStatus.SUBMITTED);
        qaPass.setSubmittedAt(LocalDateTime.now());
        QuizAttempt qaFail = new QuizAttempt();
        qaFail.setQuiz(quiz);
        qaFail.setStudent(student);
        qaFail.setAttemptNumber(2);
        qaFail.setObtainedMarks(new BigDecimal("20"));
        qaFail.setStatus(QuizAttemptStatus.SUBMITTED);
        qaFail.setSubmittedAt(LocalDateTime.now());

        Exam exam = new Exam();
        exam.setId(201);
        exam.setTitle("Final Exam");
        exam.setMaxMarks(new BigDecimal("50"));
        exam.setPassingMarks(new BigDecimal("25"));
        ExamAttempt ea = new ExamAttempt();
        ea.setExam(exam);
        ea.setStudent(student);
        ea.setAttemptNumber(1);
        ea.setObtainedMarks(new BigDecimal("45"));
        ea.setStatus("GRADED");
        ea.setSubmittedAt(LocalDateTime.now());

        when(exportLogRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(instructorRosterService.getRosterSummary(10, instructor))
                .thenReturn(new CourseRosterSummaryResponse(10, "Systems", 5, 2, 2, 1, 60.0, 4));
        when(quizAttemptRepository.findAttemptsForPerformanceExport(eq(10), isNull(), eq(true), any(), any()))
                .thenReturn(List.of(qaPass, qaFail));
        when(examAttemptRepository.findAttemptsForPerformanceExport(eq(10), isNull(), eq(true), any(), any()))
                .thenReturn(List.of(ea));
        when(instructorMissedTopicsService.getMissedTopicsAnalytics(
                eq(instructor), eq(10), eq(10), eq("ALL"), any(), any(), any(), eq(true), any(), any()))
                .thenReturn(new MissedTopicsAnalyticsResponse());
        when(reportRenderer.renderPdf(any())).thenReturn(new byte[]{10, 20, 30});

        GeneratedExportArtifact artifact = worker.executeExportJob(log, instructor, 10);
        assertEquals("application/pdf", artifact.contentType());
        assertEquals("COMPLETED", artifact.exportLog().getStatus());
        assertEquals(5, artifact.exportLog().getRowCount()); // 3 attempts + 2 assessment summaries
        assertEquals(3L, artifact.exportLog().getFileSizeBytes());
        assertNotNull(artifact.exportLog().getSha256Checksum());
        assertTrue(artifact.exportLog().getFileName().endsWith(".pdf"));
        verify(objectStorageService).upload(eq("exports/performance/course-10/job-pdf-1.pdf"), any(), eq(3L), eq("application/pdf"));
    }

    @Test
    void processExportJobAsync_notifiesOnCsvSuccessAndMarksFailedOnError() {
        worker.processExportJobAsync("missing", 10);
        verify(reportRenderer, never()).renderCsv(any());

        PerformanceExportLog log = exportLog("job-csv-1", "CSV", "QUIZ");
        when(exportLogRepository.findByJobIdWithDetails("job-csv-1")).thenReturn(Optional.of(log));
        when(exportLogRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(instructorRosterService.getRosterSummary(10, instructor))
                .thenReturn(new CourseRosterSummaryResponse(10, "Systems", 1, 0, 1, 0, 10.0, 1));
        when(quizAttemptRepository.findAttemptsForPerformanceExport(eq(10), any(), eq(true), any(), any()))
                .thenReturn(List.of());
        when(instructorMissedTopicsService.getMissedTopicsAnalytics(any(), any(), anyInt(), any(), any(), any(), any(), anyBoolean(), any(), any()))
                .thenReturn(new MissedTopicsAnalyticsResponse());
        when(reportRenderer.renderCsv(any())).thenReturn("csv-data".getBytes());

        worker.processExportJobAsync("job-csv-1", 5);
        assertEquals("COMPLETED", log.getStatus());
        verify(notificationService).notify(eq(instructor), eq("PERFORMANCE_EXPORT_READY"), any(com.olp.dto.NotificationPayload.class));

        // Failure marks FAILED with errorMessage
        PerformanceExportLog failLog = exportLog("job-fail", "CSV", "ALL");
        when(exportLogRepository.findByJobIdWithDetails("job-fail")).thenReturn(Optional.of(failLog));
        when(instructorRosterService.getRosterSummary(10, instructor))
                .thenThrow(new IllegalStateException("Storage failure"));

        worker.processExportJobAsync("job-fail", 10);
        assertEquals("FAILED", failLog.getStatus());
        assertEquals("Storage failure", failLog.getErrorMessage());
        assertNotNull(failLog.getCompletedAt());
    }

    @Test
    void executeExportJob_verifiesAccumulatorMathBoundariesDatesAndNullBranches() {
        PerformanceExportLog log = exportLog("job-math", "PDF", "ALL");
        log.setPublishedOnly(false);
        log.setIncludeCompletionMetrics(false);
        log.setIncludeMissedTopics(false);
        log.setStartDate(LocalDateTime.of(2026, 11, 1, 0, 0));
        log.setEndDate(LocalDateTime.of(2026, 11, 30, 23, 59));

        // Quiz with exact passingMarks == obtainedMarks boundary (40.0 == 40.0 -> passed=true) + null marks/status fallbacks
        Quiz quiz = new Quiz();
        quiz.setId(301);
        quiz.setTitle("Exact Boundary Quiz");
        quiz.setTotalMarks(BigDecimal.ZERO); // <= 0 -> falls back to 100.0
        quiz.setPassingMarks(null); // null -> 40% of 100.0 = 40.0

        QuizAttempt qBoundary = new QuizAttempt();
        qBoundary.setQuiz(quiz);
        qBoundary.setStudent(student);
        qBoundary.setAttemptNumber(null); // defaults to 1
        qBoundary.setObtainedMarks(new BigDecimal("40"));
        qBoundary.setStatus(null); // defaults to "SUBMITTED"

        QuizAttempt qZero = new QuizAttempt();
        qZero.setQuiz(quiz);
        qZero.setStudent(student);
        qZero.setAttemptNumber(2);
        qZero.setObtainedMarks(null); // defaults to 0.0
        qZero.setStatus(QuizAttemptStatus.SUBMITTED);

        Exam exam = new Exam();
        exam.setId(401);
        exam.setTitle("Exam Metrics");
        exam.setMaxMarks(new BigDecimal("50"));
        exam.setPassingMarks(new BigDecimal("25"));
        ExamAttempt eAttempt = new ExamAttempt();
        eAttempt.setExam(exam);
        eAttempt.setStudent(student);
        eAttempt.setAttemptNumber(null);
        eAttempt.setTotalMarks(BigDecimal.ZERO); // fallback to exam.maxMarks = 50
        eAttempt.setObtainedMarks(new BigDecimal("25")); // 50.0% >= 25 passing
        eAttempt.setStatus(null);

        when(exportLogRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(quizAttemptRepository.findAttemptsForPerformanceExport(eq(10), isNull(), eq(false), eq(log.getStartDate()), eq(log.getEndDate())))
                .thenReturn(List.of(qBoundary, qZero));
        when(examAttemptRepository.findAttemptsForPerformanceExport(eq(10), isNull(), eq(false), eq(log.getStartDate()), eq(log.getEndDate())))
                .thenReturn(List.of(eAttempt));

        org.mockito.ArgumentCaptor<PerformanceReportRenderer.PerformanceReportData> dataCaptor =
                org.mockito.ArgumentCaptor.forClass(PerformanceReportRenderer.PerformanceReportData.class);
        when(reportRenderer.renderPdf(dataCaptor.capture())).thenReturn("pdf".getBytes());

        worker.executeExportJob(log, null, 5);

        PerformanceReportRenderer.PerformanceReportData captured = dataCaptor.getValue();
        assertEquals("Instructor", captured.getGeneratedByName());
        assertEquals(3, captured.getStudentAttempts().size());
        assertEquals(40.0, captured.getStudentAttempts().get(0).getPercentage(), 0.01);
        assertTrue(captured.getStudentAttempts().get(0).isPassed());
        assertFalse(captured.getStudentAttempts().get(1).isPassed());
        assertEquals(50.0, captured.getStudentAttempts().get(2).getPercentage(), 0.01);
        assertTrue(captured.getStudentAttempts().get(2).isPassed());

        assertEquals(2, captured.getAssessmentSummaries().size());
        var quizSummary = captured.getAssessmentSummaries().get(0);
        assertEquals(2, quizSummary.getAttemptCount());
        assertEquals(20.0, quizSummary.getAverageMarks(), 0.01);
        assertEquals(40.0, quizSummary.getHighestMarks(), 0.01);
        assertEquals(0.0, quizSummary.getLowestMarks(), 0.01);
        assertEquals(50.0, quizSummary.getPassRatePercentage(), 0.01);
        assertEquals(100.0, quizSummary.getMaxMarks(), 0.01);

        // Exam-only scope skips quizAttemptRepository; notification exception is swallowed cleanly
        PerformanceExportLog examOnlyLog = exportLog("job-ex-only", "CSV", "EXAM");
        examOnlyLog.setAssessmentId(401);
        examOnlyLog.setIncludeCompletionMetrics(false);
        examOnlyLog.setIncludeMissedTopics(false);
        when(exportLogRepository.findByJobIdWithDetails("job-ex-only")).thenReturn(Optional.of(examOnlyLog));
        when(examAttemptRepository.findAttemptsForPerformanceExport(eq(10), eq(401), eq(true), any(), any()))
                .thenReturn(List.of(eAttempt));
        when(reportRenderer.renderCsv(any())).thenReturn("csv".getBytes());
        doThrow(new RuntimeException("notif failed")).when(notificationService)
                .notify(any(), anyString(), any(com.olp.dto.NotificationPayload.class));

        assertDoesNotThrow(() -> worker.processExportJobAsync("job-ex-only", 5));
        assertEquals("COMPLETED", examOnlyLog.getStatus());
    }
}
