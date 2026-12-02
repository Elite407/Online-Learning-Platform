package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * Service for Phase 6 Admin Examination Oversight:
 * - ADM-041 (FR-A17): Platform-wide exam schedules and monitoring logs
 * - ADM-042 (FR-A18): Cross-course flagged exam incidents
 * - ADM-043 (FR-A19): Invalidate exam attempt for confirmed malpractice
 */
@Service
public class AdminExamService {

    private final ExamRepository examRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final ExamAttemptReviewHistoryRepository reviewHistoryRepository;
    private final ExamMonitoringLogService monitoringLogService;
    private final ExamAttemptReviewService attemptReviewService;
    private final AdminAuditService adminAuditService;
    private final NotificationService notificationService;

    @Autowired
    public AdminExamService(
            ExamRepository examRepository,
            ExamAttemptRepository examAttemptRepository,
            ExamAttemptReviewHistoryRepository reviewHistoryRepository,
            @Autowired(required = false) ExamMonitoringLogService monitoringLogService,
            @Autowired(required = false) ExamAttemptReviewService attemptReviewService,
            @Autowired(required = false) AdminAuditService adminAuditService,
            @Autowired(required = false) NotificationService notificationService) {
        this.examRepository = examRepository;
        this.examAttemptRepository = examAttemptRepository;
        this.reviewHistoryRepository = reviewHistoryRepository;
        this.monitoringLogService = monitoringLogService;
        this.attemptReviewService = attemptReviewService;
        this.adminAuditService = adminAuditService;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public List<AdminExamScheduleResponse> getExamSchedules(Integer courseId, String status) {
        return examRepository.findAll().stream()
                .filter(e -> e.getCourse() != null && !e.getCourse().isDeleted())
                .filter(e -> courseId == null || e.getCourse().getId().equals(courseId))
                .filter(e -> status == null || status.isBlank() || status.equalsIgnoreCase(e.getStatus()))
                .sorted(Comparator.comparing(Exam::getStartWindow, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(e -> new AdminExamScheduleResponse(
                        e.getId(),
                        e.getTitle(),
                        e.getCourse().getId(),
                        e.getCourse().getTitle(),
                        e.getStartWindow(),
                        e.getEndWindow(),
                        e.getDurationMinutes(),
                        e.getTimeZone(),
                        e.getStatus(),
                        examAttemptRepository.findByExamId(e.getId()).size()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ExamAttemptMonitoringSummaryResponse> getExamMonitoringLogs(
            User admin, Integer examId, Boolean flaggedOnly) {
        if (monitoringLogService == null) {
            throw new IllegalStateException("ExamMonitoringLogService is not configured");
        }
        return monitoringLogService.getExamAttemptMonitoringList(admin, examId, flaggedOnly);
    }

    @Transactional(readOnly = true)
    public ExamMonitoringTimelineResponse getAttemptTimeline(User admin, Integer attemptId) {
        if (monitoringLogService == null) {
            throw new IllegalStateException("ExamMonitoringLogService is not configured");
        }
        return monitoringLogService.getAttemptTimeline(admin, attemptId);
    }

    @Transactional(readOnly = true)
    public List<FlaggedAttemptSummaryResponse> getFlaggedIncidents(
            User admin, Integer courseId, Integer examId, ExamAttemptReviewStatus status) {
        if (attemptReviewService == null) {
            throw new IllegalStateException("ExamAttemptReviewService is not configured");
        }
        return attemptReviewService.getFlaggedAttempts(admin, courseId, examId, status);
    }

    /**
     * ADM-043 (FR-A19): Invalidate an exam attempt due to confirmed malpractice.
     */
    @Transactional
    public FlaggedAttemptSummaryResponse invalidateExamAttempt(
            User admin, Integer attemptId, AdminInvalidateAttemptRequest request) {
        if (request == null || request.getReason() == null || request.getReason().isBlank()) {
            throw new IllegalArgumentException("Invalidation reason is required");
        }

        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Exam attempt not found: " + attemptId));

        if (attempt.getReviewStatus() == ExamAttemptReviewStatus.INVALIDATED
                || "INVALIDATED".equalsIgnoreCase(attempt.getStatus())) {
            throw new IllegalArgumentException("Exam attempt is already invalidated");
        }

        String prevReviewStatus = attempt.getReviewStatus() != null
                ? attempt.getReviewStatus().name()
                : ExamAttemptReviewStatus.NONE.name();
        String prevAttemptStatus = attempt.getStatus();
        String reason = request.getReason().trim();
        String notes = (request.getNotes() != null && !request.getNotes().isBlank())
                ? request.getNotes().trim()
                : reason;

        LocalDateTime now = LocalDateTime.now();
        attempt.setStatus("INVALIDATED");
        attempt.setObtainedMarks(BigDecimal.ZERO);
        attempt.setIsLocked(true);
        attempt.setReviewStatus(ExamAttemptReviewStatus.INVALIDATED);
        attempt.setReviewNotes("[INVALIDATED] " + notes);
        attempt.setReviewedBy(admin);
        attempt.setReviewedAt(now);

        ExamAttempt saved = examAttemptRepository.save(attempt);

        ExamAttemptReviewHistory history = new ExamAttemptReviewHistory(
                saved,
                prevReviewStatus,
                ExamAttemptReviewStatus.INVALIDATED.name(),
                "INVALIDATE",
                notes,
                "INVALIDATE_ATTEMPT",
                admin,
                now
        );
        reviewHistoryRepository.save(history);

        if (adminAuditService != null) {
            adminAuditService.recordLog(admin, "EXAM_ATTEMPT_INVALIDATED", "EXAM_ATTEMPT",
                    String.valueOf(attemptId),
                    saved.getExam() != null ? saved.getExam().getTitle() : "Attempt #" + attemptId,
                    "Invalidated attempt for malpractice: " + reason,
                    prevAttemptStatus + "/" + prevReviewStatus,
                    "INVALIDATED",
                    null);
        }

        if (notificationService != null && saved.getStudent() != null) {
            String examTitle = saved.getExam() != null ? saved.getExam().getTitle() : "Examination";
            notificationService.notify(saved.getStudent(), "EXAM_ATTEMPT_INVALIDATED",
                    new NotificationPayload(
                            "Exam Attempt Invalidated",
                            "Your attempt #" + saved.getAttemptNumber() + " for '" + examTitle
                                    + "' was invalidated due to confirmed malpractice. Reason: " + reason,
                            "/student/exams",
                            true
                    ));
        }

        return new FlaggedAttemptSummaryResponse(
                saved.getId(),
                saved.getExam() != null ? saved.getExam().getId() : null,
                saved.getExam() != null ? saved.getExam().getTitle() : null,
                saved.getExam() != null && saved.getExam().getCourse() != null ? saved.getExam().getCourse().getId() : null,
                saved.getStudent() != null ? saved.getStudent().getId() : null,
                saved.getStudent() != null ? saved.getStudent().getName() : null,
                saved.getAttemptNumber(),
                saved.getTabSwitchCount(),
                saved.getFullscreenExitCount(),
                saved.getMonitoringFlags(),
                saved.getReviewStatus(),
                saved.getReviewNotes(),
                admin != null ? admin.getId() : null,
                admin != null ? admin.getName() : null,
                saved.getReviewedAt(),
                saved.getEscalatedAt(),
                saved.getEscalationRecommendation()
        );
    }
}
