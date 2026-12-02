package com.olp.controller;

import com.olp.entity.User;
import com.olp.service.AdminReportService;
import com.olp.service.AdminReportService.GeneratedReport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * ADM-028 (FR-A21): REST controller for exporting platform usage, engagement, and growth reports.
 */
@RestController
@RequestMapping("/api/admin/reports")
@PreAuthorize("@rbac.hasPermission('EXPORT_REPORTS')")
public class AdminReportController {

    private final AdminReportService adminReportService;

    @Autowired
    public AdminReportController(AdminReportService adminReportService) {
        this.adminReportService = adminReportService;
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportPlatformReport(
            @AuthenticationPrincipal User admin,
            @RequestParam(defaultValue = "CSV") String format) {
        GeneratedReport report = adminReportService.exportPlatformReport(admin, format);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(report.contentType()));
        headers.setContentDisposition(ContentDisposition.attachment().filename(report.fileName()).build());
        return ResponseEntity.ok().headers(headers).body(report.bytes());
    }
}
