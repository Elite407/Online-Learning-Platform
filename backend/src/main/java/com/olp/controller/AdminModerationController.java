package com.olp.controller;

import com.olp.dto.*;
import com.olp.entity.User;
import com.olp.service.AdminModerationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for Phase 4 Content Moderation (ADM-035, ADM-036, ADM-037, ADM-038).
 */
@RestController
public class AdminModerationController {

    private final AdminModerationService moderationService;

    @Autowired
    public AdminModerationController(AdminModerationService moderationService) {
        this.moderationService = moderationService;
    }

    /** Authenticated users can flag a course, discussion, reply, or review. */
    @PostMapping("/api/moderation/reports")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ContentReportResponse> reportContent(
            @AuthenticationPrincipal User reporter,
            @RequestBody ContentReportRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(moderationService.reportContent(reporter, request));
    }

    /** ADM-035 & ADM-037: Prioritized moderation queue ordered by severity and age. */
    @GetMapping("/api/admin/moderation/queue")
    @PreAuthorize("@rbac.hasPermission('MODERATE_CONTENT')")
    public ResponseEntity<List<ContentReportResponse>> getModerationQueue(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String severity) {
        return ResponseEntity.ok(moderationService.getModerationQueue(status, targetType, severity));
    }

    /** ADM-035: Inspect a specific flagged content report. */
    @GetMapping("/api/admin/moderation/reports/{reportId}")
    @PreAuthorize("@rbac.hasPermission('MODERATE_CONTENT')")
    public ResponseEntity<ContentReportResponse> getReportDetails(@PathVariable Integer reportId) {
        return ResponseEntity.ok(moderationService.getReportDetails(reportId));
    }

    /** ADM-036 & ADM-038: Execute REMOVE, EDIT, or DISMISS action and notify the author. */
    @PostMapping("/api/admin/moderation/reports/{reportId}/action")
    @PreAuthorize("@rbac.hasPermission('MODERATE_CONTENT')")
    public ResponseEntity<ContentReportResponse> moderateContent(
            @AuthenticationPrincipal User admin,
            @PathVariable Integer reportId,
            @RequestBody ModerationActionRequest request) {
        return ResponseEntity.ok(moderationService.moderateContent(admin, reportId, request));
    }
}
