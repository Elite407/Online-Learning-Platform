package com.olp.controller;

import com.olp.dto.*;
import com.olp.entity.ReportedQuestionStatus;
import com.olp.entity.User;
import com.olp.service.AdminQuestionReportService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST controller for Phase 5 Admin Question Reporting Oversight (ADM-039, ADM-040).
 */
@RestController
@RequestMapping("/api/admin/reported-questions")
public class AdminQuestionReportController {

    private final AdminQuestionReportService questionReportService;

    @Autowired
    public AdminQuestionReportController(AdminQuestionReportService questionReportService) {
        this.questionReportService = questionReportService;
    }

    /** ADM-039 (FR-A15): View escalated question reports (or filter by course/status). */
    @GetMapping("/escalated")
    @PreAuthorize("@rbac.hasPermission('REVIEW_QUESTION_REPORTS')")
    public ResponseEntity<List<ReportedQuestionInboxResponse>> getEscalatedReports(
            @AuthenticationPrincipal User admin,
            @RequestParam(required = false) Integer courseId,
            @RequestParam(required = false) ReportedQuestionStatus status) {
        return ResponseEntity.ok(questionReportService.getEscalatedReports(admin, courseId, status));
    }

    /** ADM-039 (FR-A15): Trigger SLA escalation check for overdue unresolved reports. */
    @PostMapping("/escalate-overdue")
    @PreAuthorize("@rbac.hasPermission('REVIEW_QUESTION_REPORTS')")
    public ResponseEntity<Map<String, Object>> runSlaEscalationCheck(@AuthenticationPrincipal User admin) {
        return ResponseEntity.ok(questionReportService.runSlaEscalationCheck(admin));
    }

    /** ADM-040 (FR-A16): Override/finalize a disputed question report and optionally re-grade attempts. */
    @PostMapping("/{reportedQuestionId}/override")
    @PreAuthorize("@rbac.hasPermission('REVIEW_QUESTION_REPORTS')")
    public ResponseEntity<AdminQuestionReportOverrideResponse> overrideAndFinalize(
            @AuthenticationPrincipal User admin,
            @PathVariable Integer reportedQuestionId,
            @RequestBody AdminQuestionReportOverrideRequest request) {
        return ResponseEntity.ok(questionReportService.overrideAndFinalize(admin, reportedQuestionId, request));
    }
}
