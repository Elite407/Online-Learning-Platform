package com.olp.controller;

import com.olp.dto.*;
import com.olp.entity.User;
import com.olp.service.AdminCommunicationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST controller for Phase 3 Admin Communication:
 * - ADM-031 (FR-A28): /api/admin/notification-templates
 * - ADM-030 (FR-A27): /api/admin/announcements
 */
@RestController
@RequestMapping("/api/admin")
public class AdminCommunicationController {

    private final AdminCommunicationService communicationService;

    @Autowired
    public AdminCommunicationController(AdminCommunicationService communicationService) {
        this.communicationService = communicationService;
    }

    // --- ADM-031: Notification Templates ---

    @GetMapping("/notification-templates")
    @PreAuthorize("@rbac.hasPermission('MANAGE_TEMPLATES')")
    public ResponseEntity<List<NotificationTemplateResponse>> listTemplates() {
        return ResponseEntity.ok(communicationService.listTemplates());
    }

    @GetMapping("/notification-templates/{templateKey}")
    @PreAuthorize("@rbac.hasPermission('MANAGE_TEMPLATES')")
    public ResponseEntity<NotificationTemplateResponse> getTemplate(@PathVariable String templateKey) {
        return ResponseEntity.ok(communicationService.getTemplate(templateKey));
    }

    @PutMapping("/notification-templates/{templateKey}")
    @PreAuthorize("@rbac.hasPermission('MANAGE_TEMPLATES')")
    public ResponseEntity<NotificationTemplateResponse> upsertTemplate(
            @AuthenticationPrincipal User actor,
            @PathVariable String templateKey,
            @RequestBody NotificationTemplateRequest request) {
        return ResponseEntity.ok(communicationService.upsertTemplate(actor, templateKey, request));
    }

    @PostMapping("/notification-templates/{templateKey}/preview")
    @PreAuthorize("@rbac.hasPermission('MANAGE_TEMPLATES')")
    public ResponseEntity<Map<String, String>> previewTemplate(
            @PathVariable String templateKey,
            @RequestBody(required = false) Map<String, String> variables) {
        return ResponseEntity.ok(communicationService.renderTemplatePreview(templateKey, variables));
    }

    // --- ADM-030: Platform-Wide Broadcast Announcements ---

    @GetMapping("/announcements")
    @PreAuthorize("@rbac.hasPermission('MANAGE_ANNOUNCEMENTS')")
    public ResponseEntity<List<PlatformAnnouncementResponse>> listAnnouncements() {
        return ResponseEntity.ok(communicationService.listAnnouncements());
    }

    @PostMapping("/announcements")
    @PreAuthorize("@rbac.hasPermission('MANAGE_ANNOUNCEMENTS')")
    public ResponseEntity<PlatformAnnouncementResponse> broadcastAnnouncement(
            @AuthenticationPrincipal User actor,
            @RequestBody PlatformAnnouncementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(communicationService.broadcastAnnouncement(actor, request));
    }
}
