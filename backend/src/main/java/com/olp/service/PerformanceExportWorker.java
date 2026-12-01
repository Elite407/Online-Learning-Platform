package com.olp.service;

import com.olp.dto.CourseRosterSummaryResponse;
import com.olp.dto.MissedTopicsAnalyticsResponse;
import com.olp.dto.NotificationPayload;
import com.olp.entity.Course;
import com.olp.entity.Exam;
import com.olp.entity.ExamAttempt;
import com.olp.entity.PerformanceExportLog;
import com.olp.entity.Quiz;
import com.olp.entity.QuizAttempt;
import com.olp.entity.User;
import com.olp.repository.ExamAttemptRepository;
import com.olp.repository.PerformanceExportLogRepository;
import com.olp.repository.QuizAttemptRepository;
import com.olp.service.PerformanceReportRenderer.AssessmentSummaryRow;
import com.olp.service.PerformanceReportRenderer.PerformanceReportData;
import com.olp.service.PerformanceReportRenderer.StudentAttemptRow;
import com.olp.service.storage.ObjectStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Worker service executing performance report generation synchronously or asynchronously
 * on Spring's bounded taskExecutor (Step 60 / FR-I47).
 * Reuses FR-I44, FR-I45, and FR-I46 queries/services and stores artifacts via ObjectStorageService.
 */
@Service
public class PerformanceExportWorker {

    private static final Logger log = LoggerFactory.getLogger(PerformanceExportWorker.class);
    private static final DateTimeFormatter FILE_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final PerformanceExportLogRepository exportLogRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final InstructorRosterService instructorRosterService;
    private final InstructorMissedTopicsService instructorMissedTopicsService;
    private final PerformanceReportRenderer reportRenderer;
    private final ObjectStorageService objectStorageService;
    private final NotificationService notificationService;

    public PerformanceExportWorker(
            PerformanceExportLogRepository exportLogRepository,
            QuizAttemptRepository quizAttemptRepository,
            ExamAttemptRepository examAttemptRepository,
            InstructorRosterService instructorRosterService,
            InstructorMissedTopicsService instructorMissedTopicsService,
            PerformanceReportRenderer reportRenderer,
            ObjectStorageService objectStorageService,
            NotificationService notificationService) {
        this.exportLogRepository = exportLogRepository;
        this.quizAttemptRepository = quizAttemptRepository;
        this.examAttemptRepository = examAttemptRepository;
        this.instructorRosterService = instructorRosterService;
        this.instructorMissedTopicsService = instructorMissedTopicsService;
        this.reportRenderer = reportRenderer;
        this.objectStorageService = objectStorageService;
        this.notificationService = notificationService;
    }

    public record GeneratedExportArtifact(byte[] bytes, String contentType, PerformanceExportLog exportLog) {
    }

    /**
     * Background execution path for large performance report exports (FR-I47).
     */
    @Async("taskExecutor")
    @Transactional
    public void processExportJobAsync(String jobId, int topNMissedTopics) {
        PerformanceExportLog exportLog = exportLogRepository.findByJobIdWithDetails(jobId).orElse(null);
        if (exportLog == null) {
            log.warn("Async performance export job {} not found", jobId);
            return;
        }
        try {
            GeneratedExportArtifact artifact = executeExportJob(exportLog, exportLog.getRequestedBy(), topNMissedTopics);
            notifyExportReady(artifact.exportLog());
        } catch (Exception ex) {
            log.error("Async performance export job {} failed: {}", jobId, ex.getMessage(), ex);
            exportLog.setStatus("FAILED");
            exportLog.setCompletedAt(LocalDateTime.now());
            exportLog.setErrorMessage(ex.getMessage() != null ? ex.getMessage() : "Export generation failed");
            exportLogRepository.save(exportLog);
        }
    }

    /**
     * Core report builder shared by both synchronous and asynchronous export paths.
     * Reuses FR-I44 attempt queries, FR-I45 roster/completion summary, and FR-I46 missed topics.
     */
    @Transactional
    public GeneratedExportArtifact executeExportJob(
            PerformanceExportLog exportLog,
            User actor,
            int topNMissedTopics) {

        exportLog.setStatus("PROCESSING");
        exportLog.setStartedAt(LocalDateTime.now());
        exportLogRepository.save(exportLog);

        Course course = exportLog.getCourse();
        Integer courseId = course.getId();
        String scope = exportLog.getAssessmentType();
        Integer assessmentId = exportLog.getAssessmentId();
        boolean publishedOnly = Boolean.TRUE.equals(exportLog.getPublishedOnly());
        LocalDateTime startDate = exportLog.getStartDate();
        LocalDateTime endDate = exportLog.getEndDate();

        PerformanceReportData data = new PerformanceReportData();
        data.setCourseId(courseId);
        data.setCourseTitle(course.getTitle());
        data.setGeneratedByName(actor != null ? actor.getName() : "Instructor");
        data.setGeneratedAt(LocalDateTime.now());
        data.setAssessmentType(scope);
        data.setAssessmentId(assessmentId);
        data.setStartDate(startDate);
        data.setEndDate(endDate);
        data.setPublishedOnly(publishedOnly);

        // 1. Reuse FR-I45 completion/progress summary from roster data
        if (Boolean.TRUE.equals(exportLog.getIncludeCompletionMetrics())) {
            CourseRosterSummaryResponse summary = instructorRosterService.getRosterSummary(courseId, actor);
            data.setCompletionSummary(summary);
        }

        // 2. Reuse FR-I44 published/submitted quiz and exam attempt performance data
        List<StudentAttemptRow> attemptRows = new ArrayList<>();
        Map<String, AssessmentAccumulator> assessmentMap = new LinkedHashMap<>();

        if ("ALL".equals(scope) || "QUIZ".equals(scope)) {
            Integer quizFilter = "QUIZ".equals(scope) ? assessmentId : null;
            List<QuizAttempt> quizAttempts = quizAttemptRepository.findAttemptsForPerformanceExport(
                    courseId, quizFilter, publishedOnly, startDate, endDate);
            for (QuizAttempt attempt : quizAttempts) {
                Quiz quiz = attempt.getQuiz();
                User student = attempt.getStudent();
                double obtained = toDouble(attempt.getObtainedMarks());
                double max = positiveOrDefault(quiz.getTotalMarks(), 100.0);
                double passing = quiz.getPassingMarks() != null ? toDouble(quiz.getPassingMarks()) : max * 0.4;
                double pct = max > 0 ? round1((obtained * 100.0) / max) : 0.0;
                boolean passed = obtained >= passing;

                attemptRows.add(new StudentAttemptRow(
                        "QUIZ",
                        quiz.getId(),
                        quiz.getTitle(),
                        student.getId(),
                        student.getName(),
                        student.getEmail(),
                        attempt.getAttemptNumber() != null ? attempt.getAttemptNumber() : 1,
                        obtained,
                        max,
                        pct,
                        passed,
                        attempt.getStatus() != null ? attempt.getStatus().name() : "SUBMITTED",
                        attempt.getSubmittedAt()));

                String key = "QUIZ:" + quiz.getId();
                assessmentMap.computeIfAbsent(key, k -> new AssessmentAccumulator("QUIZ", quiz.getId(), quiz.getTitle(), max))
                        .record(obtained, passed);
            }
        }

        if ("ALL".equals(scope) || "EXAM".equals(scope)) {
            Integer examFilter = "EXAM".equals(scope) ? assessmentId : null;
            List<ExamAttempt> examAttempts = examAttemptRepository.findAttemptsForPerformanceExport(
                    courseId, examFilter, publishedOnly, startDate, endDate);
            for (ExamAttempt attempt : examAttempts) {
                Exam exam = attempt.getExam();
                User student = attempt.getStudent();
                double obtained = toDouble(attempt.getObtainedMarks());
                BigDecimal maxSource = attempt.getTotalMarks() != null && attempt.getTotalMarks().compareTo(BigDecimal.ZERO) > 0
                        ? attempt.getTotalMarks()
                        : exam.getMaxMarks();
                double max = positiveOrDefault(maxSource, 100.0);
                double passing = exam.getPassingMarks() != null ? toDouble(exam.getPassingMarks()) : max * 0.4;
                double pct = max > 0 ? round1((obtained * 100.0) / max) : 0.0;
                boolean passed = obtained >= passing;

                attemptRows.add(new StudentAttemptRow(
                        "EXAM",
                        exam.getId(),
                        exam.getTitle(),
                        student.getId(),
                        student.getName(),
                        student.getEmail(),
                        attempt.getAttemptNumber() != null ? attempt.getAttemptNumber() : 1,
                        obtained,
                        max,
                        pct,
                        passed,
                        attempt.getStatus() != null ? attempt.getStatus() : "SUBMITTED",
                        attempt.getSubmittedAt()));

                String key = "EXAM:" + exam.getId();
                assessmentMap.computeIfAbsent(key, k -> new AssessmentAccumulator("EXAM", exam.getId(), exam.getTitle(), max))
                        .record(obtained, passed);
            }
        }

        List<AssessmentSummaryRow> summaryRows = new ArrayList<>();
        for (AssessmentAccumulator acc : assessmentMap.values()) {
            summaryRows.add(acc.toRow());
        }
        data.setAssessmentSummaries(summaryRows);
        data.setStudentAttempts(attemptRows);

        // 3. Reuse FR-I46 commonly missed topics & questions analytics
        if (Boolean.TRUE.equals(exportLog.getIncludeMissedTopics())) {
            MissedTopicsAnalyticsResponse missedTopics = instructorMissedTopicsService.getMissedTopicsAnalytics(
                    actor,
                    courseId,
                    topNMissedTopics,
                    scope,
                    assessmentId,
                    startDate != null ? startDate.toString() : null,
                    endDate != null ? endDate.toString() : null,
                    publishedOnly,
                    null,
                    null);
            data.setMissedTopics(missedTopics);
        }

        // 4. Render requested format (CSV or PDF)
        String format = exportLog.getFormat().toUpperCase(Locale.ROOT);
        byte[] content;
        String contentType;
        String extension;
        if ("PDF".equals(format)) {
            content = reportRenderer.renderPdf(data);
            contentType = "application/pdf";
            extension = "pdf";
        } else {
            content = reportRenderer.renderCsv(data);
            contentType = "text/csv; charset=UTF-8";
            extension = "csv";
        }

        String fileName = "course-" + courseId + "-performance-"
                + LocalDateTime.now().format(FILE_TS) + "." + extension;
        String storageKey = "exports/performance/course-" + courseId + "/" + exportLog.getJobId() + "." + extension;

        objectStorageService.upload(
                storageKey,
                new ByteArrayInputStream(content),
                content.length,
                contentType);

        exportLog.setStatus("COMPLETED");
        exportLog.setRowCount(data.totalExportedRows());
        exportLog.setFileName(fileName);
        exportLog.setStorageKey(storageKey);
        exportLog.setFileSizeBytes((long) content.length);
        exportLog.setSha256Checksum(sha256Hex(content));
        exportLog.setCompletedAt(LocalDateTime.now());
        exportLog.setErrorMessage(null);
        PerformanceExportLog saved = exportLogRepository.save(exportLog);

        return new GeneratedExportArtifact(content, contentType, saved);
    }

    private void notifyExportReady(PerformanceExportLog exportLog) {
        if (notificationService == null || exportLog.getRequestedBy() == null) {
            return;
        }
        try {
            NotificationPayload payload = new NotificationPayload(
                    "Performance Report Ready (" + exportLog.getFormat() + ")",
                    "Your " + exportLog.getFormat() + " performance report for \""
                            + exportLog.getCourse().getTitle() + "\" (" + exportLog.getRowCount()
                            + " rows) is ready for download.",
                    "/api/instructor/analytics/exports/" + exportLog.getJobId() + "/download")
                    .withMetadata("jobId", exportLog.getJobId())
                    .withMetadata("courseId", exportLog.getCourse().getId())
                    .withMetadata("format", exportLog.getFormat());
            notificationService.notify(exportLog.getRequestedBy(), "PERFORMANCE_EXPORT_READY", payload);
        } catch (Exception ex) {
            log.warn("Failed to notify instructor for export job {}: {}", exportLog.getJobId(), ex.getMessage());
        }
    }

    private static double toDouble(BigDecimal val) {
        return val != null ? val.doubleValue() : 0.0;
    }

    private static double positiveOrDefault(BigDecimal val, double fallback) {
        return (val != null && val.compareTo(BigDecimal.ZERO) > 0) ? val.doubleValue() : fallback;
    }

    private static double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            return null;
        }
    }

    private static final class AssessmentAccumulator {
        private final String type;
        private final Integer id;
        private final String title;
        private final double maxMarks;
        private int count;
        private int passedCount;
        private double sum;
        private double highest = Double.NEGATIVE_INFINITY;
        private double lowest = Double.POSITIVE_INFINITY;

        private AssessmentAccumulator(String type, Integer id, String title, double maxMarks) {
            this.type = type;
            this.id = id;
            this.title = title;
            this.maxMarks = maxMarks;
        }

        private void record(double marks, boolean passed) {
            this.count++;
            if (passed) {
                this.passedCount++;
            }
            this.sum += marks;
            if (marks > this.highest) {
                this.highest = marks;
            }
            if (marks < this.lowest) {
                this.lowest = marks;
            }
        }

        private AssessmentSummaryRow toRow() {
            double avg = count > 0 ? round1(sum / count) : 0.0;
            double high = count > 0 ? round1(highest) : 0.0;
            double low = count > 0 ? round1(lowest) : 0.0;
            double passRate = count > 0 ? round1((passedCount * 100.0) / count) : 0.0;
            return new AssessmentSummaryRow(type, id, title, count, avg, high, low, round1(maxMarks), passRate);
        }
    }
}
