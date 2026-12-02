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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Step 60 / FR-I47 — Instructor Performance Report Export Orchestrator.
 *
 * Enforces strict instructor course ownership (DR-05, NFR-30), routes large exports to
 * asynchronous background jobs, logs every export attempt in performance_export_logs,
 * and serves generated CSV/PDF downloads.
 */
@Service
public class InstructorPerformanceExportService {

    public static final int DEFAULT_ASYNC_ROW_THRESHOLD = 250;

    private final CourseRepository courseRepository;
    private final CourseInstructorRepository courseInstructorRepository;
    private final QuizRepository quizRepository;
    private final ExamRepository examRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final PerformanceExportLogRepository exportLogRepository;
    private final PerformanceExportWorker exportWorker;
    private final ObjectStorageService objectStorageService;
    private final UserRepository userRepository;

    @Value("${app.export.async-row-threshold:250}")
    private int asyncRowThreshold = DEFAULT_ASYNC_ROW_THRESHOLD;

    public InstructorPerformanceExportService(
            CourseRepository courseRepository,
            CourseInstructorRepository courseInstructorRepository,
            QuizRepository quizRepository,
            ExamRepository examRepository,
            QuizAttemptRepository quizAttemptRepository,
            ExamAttemptRepository examAttemptRepository,
            EnrollmentRepository enrollmentRepository,
            PerformanceExportLogRepository exportLogRepository,
            PerformanceExportWorker exportWorker,
            ObjectStorageService objectStorageService,
            UserRepository userRepository) {
        this.courseRepository = courseRepository;
        this.courseInstructorRepository = courseInstructorRepository;
        this.quizRepository = quizRepository;
        this.examRepository = examRepository;
        this.quizAttemptRepository = quizAttemptRepository;
        this.examAttemptRepository = examAttemptRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.exportLogRepository = exportLogRepository;
        this.exportWorker = exportWorker;
        this.objectStorageService = objectStorageService;
        this.userRepository = userRepository;
    }

    public record ExportDownloadPayload(
            byte[] bytes,
            String contentType,
            String fileName,
            PerformanceExportJobResponse job) {
    }

    public User resolveUser(Authentication authentication) {
        if (authentication == null || authentication.getPrincipal() == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof User user) {
            return user;
        }
        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new InvalidCredentialsException("User not found"));
    }

    /**
     * Initiates a performance report export (CSV or PDF).
     * Automatically runs large exports asynchronously in the background and logs every export.
     */
    @Transactional
    public PerformanceExportJobResponse requestExport(
            User currentUser,
            Integer courseId,
            PerformanceExportRequest request) {

        ExportDownloadPayload payload = executeOrQueueExport(currentUser, courseId, request);
        return payload.job();
    }

    /**
     * Requests an export and, if executed synchronously, returns the generated file bytes directly;
     * if queued asynchronously (large dataset or forceAsync=true), returns bytes=null with the PENDING job.
     */
    @Transactional
    public ExportDownloadPayload executeOrQueueExport(
            User currentUser,
            Integer courseId,
            PerformanceExportRequest rawRequest) {

        Course course = validateCourseAccess(currentUser, courseId);
        PerformanceExportRequest req = rawRequest != null ? rawRequest : new PerformanceExportRequest();

        String format = normalizeFormat(req.getFormat());
        String scope = normalizeAssessmentType(req.getAssessmentType());
        Integer assessmentId = req.getAssessmentId();
        validateAssessmentBelongsToCourse(courseId, scope, assessmentId);

        LocalDateTime startDate = parseDateTime(req.getStartDate(), false);
        LocalDateTime endDate = parseDateTime(req.getEndDate(), true);
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("startDate must be before or equal to endDate");
        }

        boolean publishedOnly = req.getPublishedOnly() == null || req.getPublishedOnly();
        boolean includeCompletion = req.getIncludeCompletionMetrics() == null || req.getIncludeCompletionMetrics();
        boolean includeMissed = req.getIncludeMissedTopics() == null || req.getIncludeMissedTopics();
        int topNMissed = req.getTopNMissedTopics() != null
                ? Math.max(1, Math.min(100, req.getTopNMissedTopics()))
                : InstructorMissedTopicsService.DEFAULT_TOP_N;

        long estimatedRows = estimateRowCount(courseId, scope, assessmentId, publishedOnly, startDate, endDate, includeCompletion);
        boolean runAsync = Boolean.TRUE.equals(req.getForceAsync()) || estimatedRows >= asyncRowThreshold;

        PerformanceExportLog log = new PerformanceExportLog();
        log.setJobId(UUID.randomUUID().toString());
        log.setCourse(course);
        log.setRequestedBy(currentUser);
        log.setFormat(format);
        log.setAssessmentType(scope);
        log.setAssessmentId(assessmentId);
        log.setStartDate(startDate);
        log.setEndDate(endDate);
        log.setPublishedOnly(publishedOnly);
        log.setIncludeCompletionMetrics(includeCompletion);
        log.setIncludeMissedTopics(includeMissed);
        log.setExecutionMode(runAsync ? "ASYNC" : "SYNC");
        log.setStatus("PENDING");
        PerformanceExportLog persisted = exportLogRepository.save(log);

        if (runAsync) {
            final String asyncJobId = persisted.getJobId();
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        exportWorker.processExportJobAsync(asyncJobId, topNMissed);
                    }
                });
            } else {
                exportWorker.processExportJobAsync(asyncJobId, topNMissed);
            }
            return new ExportDownloadPayload(null, null, null, PerformanceExportJobResponse.fromEntity(persisted));
        }

        GeneratedExportArtifact artifact = exportWorker.executeExportJob(persisted, currentUser, topNMissed);
        PerformanceExportLog completed = artifact.exportLog();
        return new ExportDownloadPayload(
                artifact.bytes(),
                artifact.contentType(),
                completed.getFileName(),
                PerformanceExportJobResponse.fromEntity(completed));
    }

    /**
     * Retrieves export job status & audit metadata (restricted to authorized course instructors/admins).
     */
    @Transactional(readOnly = true)
    public PerformanceExportJobResponse getExportJobStatus(User currentUser, String jobId) {
        PerformanceExportLog log = loadAndAuthorizeJob(currentUser, jobId);
        return PerformanceExportJobResponse.fromEntity(log);
    }

    /**
     * Downloads a completed export file from storage and increments the download audit counters.
     */
    @Transactional
    public ExportDownloadPayload downloadExportJob(User currentUser, String jobId) {
        PerformanceExportLog log = loadAndAuthorizeJob(currentUser, jobId);

        if (!"COMPLETED".equalsIgnoreCase(log.getStatus())) {
            throw new IllegalStateException("Export job " + jobId + " is not ready for download (current status: " + log.getStatus() + ")");
        }
        if (log.getStorageKey() == null || log.getStorageKey().isBlank()) {
            throw new ResourceNotFoundException("Export file artifact not found for job: " + jobId);
        }

        Resource resource = objectStorageService.loadAsResource(log.getStorageKey());
        byte[] bytes;
        try {
            bytes = resource.getContentAsByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read stored performance export artifact: " + e.getMessage(), e);
        }

        log.setDownloadedCount((log.getDownloadedCount() != null ? log.getDownloadedCount() : 0) + 1);
        log.setLastDownloadedAt(LocalDateTime.now());
        PerformanceExportLog updated = exportLogRepository.save(log);

        String contentType = "PDF".equalsIgnoreCase(updated.getFormat())
                ? "application/pdf"
                : "text/csv; charset=UTF-8";
        return new ExportDownloadPayload(
                bytes,
                contentType,
                updated.getFileName(),
                PerformanceExportJobResponse.fromEntity(updated));
    }

    /**
     * Lists export audit logs for a specific course (DR-05 restricted).
     */
    @Transactional(readOnly = true)
    public List<PerformanceExportJobResponse> getCourseExportLogs(User currentUser, Integer courseId) {
        validateCourseAccess(currentUser, courseId);
        return exportLogRepository.findByCourseIdOrderByRequestedAtDesc(courseId)
                .stream()
                .map(PerformanceExportJobResponse::fromEntity)
                .collect(Collectors.toList());
    }

    // =========================================================================
    // Validation & Estimation Helpers
    // =========================================================================

    private PerformanceExportLog loadAndAuthorizeJob(User currentUser, String jobId) {
        if (jobId == null || jobId.isBlank()) {
            throw new IllegalArgumentException("Export jobId is required");
        }
        PerformanceExportLog log = exportLogRepository.findByJobIdWithDetails(jobId.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Export job not found: " + jobId));
        validateCourseAccess(currentUser, log.getCourse().getId());
        return log;
    }

    private Course validateCourseAccess(User currentUser, Integer courseId) {
        if (currentUser == null || currentUser.getId() == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        if (courseId == null) {
            throw new IllegalArgumentException("Course ID is required");
        }

        boolean isAdmin = "admin".equalsIgnoreCase(currentUser.getRole());
        boolean isInstructor = "instructor".equalsIgnoreCase(currentUser.getRole());
        if (!isAdmin && !isInstructor) {
            throw new AccessDeniedException("Access denied: only instructors or admins can export performance reports");
        }
        if (!isAdmin && !"active".equalsIgnoreCase(currentUser.getAccountStatus())) {
            throw new AccessDeniedException("Access denied: instructor account is not active");
        }

        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));
        if (course.isDeleted()) {
            throw new ResourceNotFoundException("Course not found with id: " + courseId);
        }

        boolean isOwner = course.getInstructor() != null && currentUser.getId().equals(course.getInstructor().getId());
        boolean isCoInstructor = courseInstructorRepository.existsByCourseIdAndInstructorId(courseId, currentUser.getId());

        if (!isAdmin && !isOwner && !isCoInstructor) {
            throw new AccessDeniedException("Access denied: you can only export performance data for your own courses (DR-05)");
        }
        return course;
    }

    private void validateAssessmentBelongsToCourse(Integer courseId, String scope, Integer assessmentId) {
        if (assessmentId == null) {
            return;
        }
        if ("ALL".equals(scope)) {
            throw new IllegalArgumentException("assessmentType must be QUIZ or EXAM when assessmentId is specified");
        }
        if ("QUIZ".equals(scope)) {
            Quiz quiz = quizRepository.findById(assessmentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Quiz not found with id: " + assessmentId));
            if (quiz.getCourse() == null || !courseId.equals(quiz.getCourse().getId())) {
                throw new AccessDeniedException("Access denied: quiz " + assessmentId + " does not belong to course " + courseId);
            }
        } else if ("EXAM".equals(scope)) {
            Exam exam = examRepository.findById(assessmentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Exam not found with id: " + assessmentId));
            if (exam.getCourse() == null || !courseId.equals(exam.getCourse().getId())) {
                throw new AccessDeniedException("Access denied: exam " + assessmentId + " does not belong to course " + courseId);
            }
        }
    }

    private long estimateRowCount(
            Integer courseId,
            String scope,
            Integer assessmentId,
            boolean publishedOnly,
            LocalDateTime startDate,
            LocalDateTime endDate,
            boolean includeCompletion) {

        long rows = 0L;
        if ("ALL".equals(scope) || "QUIZ".equals(scope)) {
            Integer quizFilter = "QUIZ".equals(scope) ? assessmentId : null;
            rows += quizAttemptRepository.countAttemptsForPerformanceExport(courseId, quizFilter, publishedOnly, startDate, endDate);
        }
        if ("ALL".equals(scope) || "EXAM".equals(scope)) {
            Integer examFilter = "EXAM".equals(scope) ? assessmentId : null;
            rows += examAttemptRepository.countAttemptsForPerformanceExport(courseId, examFilter, publishedOnly, startDate, endDate);
        }
        if (includeCompletion) {
            rows += enrollmentRepository.countByCourseId(courseId);
        }
        return rows;
    }

    private static String normalizeFormat(String format) {
        if (format == null || format.isBlank()) {
            return "CSV";
        }
        String upper = format.trim().toUpperCase(Locale.ROOT);
        if (!"CSV".equals(upper) && !"PDF".equals(upper)) {
            throw new IllegalArgumentException("Unsupported export format: " + format + ". Allowed formats: CSV, PDF.");
        }
        return upper;
    }

    private static String normalizeAssessmentType(String assessmentType) {
        if (assessmentType == null || assessmentType.isBlank()) {
            return "ALL";
        }
        String upper = assessmentType.trim().toUpperCase(Locale.ROOT);
        if (!"ALL".equals(upper) && !"QUIZ".equals(upper) && !"EXAM".equals(upper)) {
            throw new IllegalArgumentException("Unsupported assessmentType: " + assessmentType + ". Allowed values: ALL, QUIZ, EXAM.");
        }
        return upper;
    }

    private static LocalDateTime parseDateTime(String input, boolean endOfDay) {
        if (input == null || input.trim().isEmpty()) {
            return null;
        }
        String trimmed = input.trim();
        try {
            LocalDate date = LocalDate.parse(trimmed);
            return endOfDay ? date.atTime(LocalTime.MAX) : date.atStartOfDay();
        } catch (DateTimeParseException ignored) {
        }
        try {
            return LocalDateTime.parse(trimmed);
        } catch (DateTimeParseException ignored) {
        }
        throw new IllegalArgumentException("Invalid date format: " + input + ". Expected yyyy-MM-dd or ISO-8601 date-time.");
    }
}
