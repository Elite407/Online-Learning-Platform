package com.olp.controller;

import com.olp.dto.*;
import com.olp.entity.User;
import com.olp.service.AdminPlatformConfigService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for Phase 2 Admin Configuration & Compliance:
 * - ADM-032 (FR-A29): /api/admin/settings
 * - ADM-048 (FR-A32): /api/admin/integrations
 * - ADM-034 (FR-A30): /api/admin/compliance
 */
@RestController
@RequestMapping("/api/admin")
public class AdminPlatformConfigController {

    private final AdminPlatformConfigService configService;

    @Autowired
    public AdminPlatformConfigController(AdminPlatformConfigService configService) {
        this.configService = configService;
    }

    // --- ADM-032: Platform Settings ---

    @GetMapping("/settings")
    @PreAuthorize("@rbac.hasPermission('MANAGE_SETTINGS')")
    public ResponseEntity<PlatformSettingsResponse> getPlatformSettings() {
        return ResponseEntity.ok(configService.getPlatformSettings());
    }

    @PutMapping("/settings")
    @PreAuthorize("@rbac.hasPermission('MANAGE_SETTINGS')")
    public ResponseEntity<PlatformSettingsResponse> updatePlatformSettings(
            @AuthenticationPrincipal User actor,
            @RequestBody PlatformSettingsUpdateRequest request) {
        return ResponseEntity.ok(configService.updatePlatformSettings(actor, request));
    }

    // --- ADM-048: Third-Party Integrations ---

    @GetMapping("/integrations")
    @PreAuthorize("@rbac.hasPermission('MANAGE_INTEGRATIONS')")
    public ResponseEntity<List<IntegrationConfigResponse>> listIntegrations() {
        return ResponseEntity.ok(configService.listIntegrations());
    }

    @PutMapping("/integrations/{type}")
    @PreAuthorize("@rbac.hasPermission('MANAGE_INTEGRATIONS')")
    public ResponseEntity<IntegrationConfigResponse> upsertIntegration(
            @AuthenticationPrincipal User actor,
            @PathVariable String type,
            @RequestBody IntegrationConfigRequest request) {
        return ResponseEntity.ok(configService.upsertIntegration(actor, type, request));
    }

    @PostMapping("/integrations/{type}/health-check")
    @PreAuthorize("@rbac.hasPermission('MANAGE_INTEGRATIONS')")
    public ResponseEntity<IntegrationConfigResponse> checkIntegrationHealth(
            @AuthenticationPrincipal User actor,
            @PathVariable String type) {
        return ResponseEntity.ok(configService.checkIntegrationHealth(actor, type));
    }

    // --- ADM-034: Data Retention & Privacy Compliance ---

    @GetMapping("/compliance/retention")
    @PreAuthorize("@rbac.hasPermission('MANAGE_COMPLIANCE')")
    public ResponseEntity<PrivacyComplianceResponse> getPrivacyCompliance() {
        return ResponseEntity.ok(configService.getPrivacyCompliance());
    }

    @PutMapping("/compliance/retention")
    @PreAuthorize("@rbac.hasPermission('MANAGE_COMPLIANCE')")
    public ResponseEntity<PrivacyComplianceResponse> updatePrivacyCompliance(
            @AuthenticationPrincipal User actor,
            @RequestBody PrivacyComplianceRequest request) {
        return ResponseEntity.ok(configService.updatePrivacyCompliance(actor, request));
    }

    @GetMapping("/compliance/users/{userId}/export")
    @PreAuthorize("@rbac.hasPermission('MANAGE_COMPLIANCE')")
    public ResponseEntity<UserDataExportResponse> exportUserData(
            @AuthenticationPrincipal User actor,
            @PathVariable Integer userId) {
        return ResponseEntity.ok(configService.exportUserData(actor, userId));
    }

    @PostMapping("/compliance/users/{userId}/anonymize")
    @PreAuthorize("@rbac.hasPermission('MANAGE_COMPLIANCE')")
    public ResponseEntity<ApiResponse> anonymizeUserForCompliance(
            @AuthenticationPrincipal User actor,
            @PathVariable Integer userId) {
        return ResponseEntity.ok(configService.anonymizeUserForCompliance(actor, userId));
    }
}
