package com.olp.controller;

import com.olp.dto.PerformanceExportJobResponse;
import com.olp.dto.PerformanceExportRequest;
import com.olp.entity.User;
import com.olp.service.InstructorPerformanceExportService;
import com.olp.service.InstructorPerformanceExportService.ExportDownloadPayload;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Step 60 / FR-I47 — Export Student Performance Reports Controller (CSV / PDF).
 * Supports synchronous downloads, background async jobs for large datasets, and audit history.
 */
@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('instructor') or hasRole('admin')")
public class InstructorPerformanceExportController {

    private final InstructorPerformanceExportService exportService;

    public InstructorPerformanceExportController(InstructorPerformanceExportService exportService) {
        this.exportService = exportService;
    }

    /**
     * POST /api/instructor/courses/{courseId}/analytics/exports
     * Triggers a CSV/PDF performance report export.
     * Returns 202 Accepted when queued as a background job, or 200 OK when completed synchronously.
     */
    @PostMapping("/instructor/courses/{courseId}/analytics/exports")
    public ResponseEntity<PerformanceExportJobResponse> createExportJob(
            @PathVariable Integer courseId,
            @RequestBody(required = false) PerformanceExportRequest request,
            Authentication authentication) {

        User currentUser = exportService.resolveUser(authentication);
        PerformanceExportJobResponse job = exportService.requestExport(currentUser, courseId, request);
        HttpStatus status = "ASYNC".equalsIgnoreCase(job.getExecutionMode()) && !"COMPLETED".equalsIgnoreCase(job.getStatus())
                ? HttpStatus.ACCEPTED
                : HttpStatus.OK;
        return ResponseEntity.status(status).body(job);
    }

    /**
     * GET /api/instructor/courses/{courseId}/analytics/exports/download
     * Direct CSV/PDF download for small reports; automatically falls back to 202 Accepted JSON
     * with job tracking metadata when the dataset exceeds the background-job threshold.
     */
    @GetMapping("/instructor/courses/{courseId}/analytics/exports/download")
    public ResponseEntity<?> directExportDownload(
            @PathVariable Integer courseId,
            @RequestParam(name = "format", defaultValue = "CSV") String format,
            @RequestParam(name = "assessmentType", defaultValue = "ALL") String assessmentType,
            @RequestParam(name = "assessmentId", required = false) Integer assessmentId,
            @RequestParam(name = "startDate", required = false) String startDate,
            @RequestParam(name = "endDate", required = false) String endDate,
            @RequestParam(name = "publishedOnly", defaultValue = "true") Boolean publishedOnly,
            @RequestParam(name = "includeCompletionMetrics", defaultValue = "true") Boolean includeCompletionMetrics,
            @RequestParam(name = "includeMissedTopics", defaultValue = "true") Boolean includeMissedTopics,
            @RequestParam(name = "topNMissedTopics", defaultValue = "10") Integer topNMissedTopics,
            @RequestParam(name = "forceAsync", defaultValue = "false") Boolean forceAsync,
            Authentication authentication) {

        User currentUser = exportService.resolveUser(authentication);
        PerformanceExportRequest req = new PerformanceExportRequest();
        req.setFormat(format);
        req.setAssessmentType(assessmentType);
        req.setAssessmentId(assessmentId);
        req.setStartDate(startDate);
        req.setEndDate(endDate);
        req.setPublishedOnly(publishedOnly);
        req.setIncludeCompletionMetrics(includeCompletionMetrics);
        req.setIncludeMissedTopics(includeMissedTopics);
        req.setTopNMissedTopics(topNMissedTopics);
        req.setForceAsync(forceAsync);

        ExportDownloadPayload payload = exportService.executeOrQueueExport(currentUser, courseId, req);
        if (payload.bytes() == null) {
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(payload.job());
        }
        return buildFileDownloadResponse(payload);
    }

    /**
     * GET /api/instructor/courses/{courseId}/analytics/exports
     * Returns the export audit log history for an instructor's course.
     */
    @GetMapping("/instructor/courses/{courseId}/analytics/exports")
    public ResponseEntity<List<PerformanceExportJobResponse>> listCourseExportLogs(
            @PathVariable Integer courseId,
            Authentication authentication) {

        User currentUser = exportService.resolveUser(authentication);
        return ResponseEntity.ok(exportService.getCourseExportLogs(currentUser, courseId));
    }

    /**
     * GET /api/instructor/analytics/exports/{jobId}
     * Polls status and audit details for a specific performance export job.
     */
    @GetMapping("/instructor/analytics/exports/{jobId}")
    public ResponseEntity<PerformanceExportJobResponse> getExportJobStatus(
            @PathVariable String jobId,
            Authentication authentication) {

        User currentUser = exportService.resolveUser(authentication);
        return ResponseEntity.ok(exportService.getExportJobStatus(currentUser, jobId));
    }

    /**
     * GET /api/instructor/analytics/exports/{jobId}/download
     * Downloads the generated CSV or PDF file for a completed export job.
     */
    @GetMapping("/instructor/analytics/exports/{jobId}/download")
    public ResponseEntity<byte[]> downloadExportJob(
            @PathVariable String jobId,
            Authentication authentication) {

        User currentUser = exportService.resolveUser(authentication);
        ExportDownloadPayload payload = exportService.downloadExportJob(currentUser, jobId);
        return buildFileDownloadResponse(payload);
    }

    private ResponseEntity<byte[]> buildFileDownloadResponse(ExportDownloadPayload payload) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(payload.contentType()));
        headers.setContentDisposition(
                ContentDisposition.attachment()
                        .filename(payload.fileName(), StandardCharsets.UTF_8)
                        .build());
        headers.setContentLength(payload.bytes().length);
        if (payload.job() != null && payload.job().getJobId() != null) {
            headers.add("X-Export-Job-Id", payload.job().getJobId());
        }
        return ResponseEntity.ok().headers(headers).body(payload.bytes());
    }
}
