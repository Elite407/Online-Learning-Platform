package com.olp.controller;

import com.olp.dto.*;
import com.olp.entity.ExamAttemptReviewStatus;
import com.olp.entity.User;
import com.olp.service.AdminExamService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for Phase 6 Admin Examination Oversight (ADM-041, ADM-042, ADM-043).
 */
@RestController
@RequestMapping("/api/admin/exams")
public class AdminExamController {

    private final AdminExamService adminExamService;

    @Autowired
    public AdminExamController(AdminExamService adminExamService) {
        this.adminExamService = adminExamService;
    }

    /** ADM-041 (FR-A17): Platform-wide exam schedules. */
    @GetMapping("/schedules")
    @PreAuthorize("@rbac.hasPermission('OVERSEE_EXAMS')")
    public ResponseEntity<List<AdminExamScheduleResponse>> getExamSchedules(
            @RequestParam(required = false) Integer courseId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(adminExamService.getExamSchedules(courseId, status));
    }

    /** ADM-041 (FR-A17): Exam monitoring logs across attempts. */
    @GetMapping("/{examId}/monitoring-logs")
    @PreAuthorize("@rbac.hasPermission('OVERSEE_EXAMS')")
    public ResponseEntity<List<ExamAttemptMonitoringSummaryResponse>> getExamMonitoringLogs(
            @AuthenticationPrincipal User admin,
            @PathVariable Integer examId,
            @RequestParam(defaultValue = "false") Boolean flaggedOnly) {
        return ResponseEntity.ok(adminExamService.getExamMonitoringLogs(admin, examId, flaggedOnly));
    }

    /** ADM-041 (FR-A17): Chronological proctoring event timeline for an attempt. */
    @GetMapping("/attempts/{attemptId}/monitoring-timeline")
    @PreAuthorize("@rbac.hasPermission('OVERSEE_EXAMS')")
    public ResponseEntity<ExamMonitoringTimelineResponse> getAttemptTimeline(
            @AuthenticationPrincipal User admin,
            @PathVariable Integer attemptId) {
        return ResponseEntity.ok(adminExamService.getAttemptTimeline(admin, attemptId));
    }

    /** ADM-042 (FR-A18): Flagged exam incidents across all courses. */
    @GetMapping("/incidents")
    @PreAuthorize("@rbac.hasPermission('OVERSEE_EXAMS')")
    public ResponseEntity<List<FlaggedAttemptSummaryResponse>> getFlaggedIncidents(
            @AuthenticationPrincipal User admin,
            @RequestParam(required = false) Integer courseId,
            @RequestParam(required = false) Integer examId,
            @RequestParam(required = false) ExamAttemptReviewStatus status) {
        return ResponseEntity.ok(adminExamService.getFlaggedIncidents(admin, courseId, examId, status));
    }

    /** ADM-043 (FR-A19): Invalidate an exam attempt for confirmed malpractice. */
    @PostMapping("/attempts/{attemptId}/invalidate")
    @PreAuthorize("@rbac.hasPermission('OVERSEE_EXAMS')")
    public ResponseEntity<FlaggedAttemptSummaryResponse> invalidateExamAttempt(
            @AuthenticationPrincipal User admin,
            @PathVariable Integer attemptId,
            @RequestBody AdminInvalidateAttemptRequest request) {
        return ResponseEntity.ok(adminExamService.invalidateExamAttempt(admin, attemptId, request));
    }
}
