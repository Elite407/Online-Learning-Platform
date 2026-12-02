package com.olp.controller;

import com.olp.dto.PayoutStatementCorrectionRequest;
import com.olp.dto.PayoutStatementGenerateRequest;
import com.olp.dto.PayoutStatementResponse;
import com.olp.entity.User;
import com.olp.service.InstructorPayoutStatementService;
import com.olp.service.InstructorPayoutStatementService.StatementPdfDownload;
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

import java.util.List;
import java.util.Map;

/**
 * Step 64 / FR-I72 — Instructor Payout Statements & TDS Controller (FR-A25, DR-PY06).
 * Generates immutable per-period payout & TDS statements, issues versioned corrections,
 * lists statement versions, and serves downloadable PDFs.
 */
@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('instructor') or hasRole('admin')")
public class InstructorPayoutStatementController {

    private final InstructorPayoutStatementService statementService;

    public InstructorPayoutStatementController(InstructorPayoutStatementService statementService) {
        this.statementService = statementService;
    }

    /**
     * GET /api/instructor/payout-statements
     * Lists instructor payout & TDS statements with pagination and optional latestOnly/periodType filters.
     */
    @GetMapping("/instructor/payout-statements")
    public ResponseEntity<Map<String, Object>> listStatements(
            @RequestParam(name = "instructorId", required = false) Integer instructorId,
            @RequestParam(name = "latestOnly", defaultValue = "false") boolean latestOnly,
            @RequestParam(name = "periodType", required = false, defaultValue = "ALL") String periodType,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            Authentication authentication) {

        User currentUser = statementService.resolveUser(authentication);
        return ResponseEntity.ok(statementService.listStatements(
                currentUser, instructorId, latestOnly, periodType, page, size));
    }

    /**
     * POST /api/instructor/payout-statements/generate
     * Generates version 1 of an immutable payout & TDS statement for a chosen period using FR-A25 admin tax rates.
     */
    @PostMapping("/instructor/payout-statements/generate")
    public ResponseEntity<PayoutStatementResponse> generateStatement(
            @RequestBody PayoutStatementGenerateRequest request,
            Authentication authentication) {

        User currentUser = statementService.resolveUser(authentication);
        PayoutStatementResponse created = statementService.generateStatement(currentUser, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * GET /api/instructor/payout-statements/{statementId}
     * Returns full details of a specific immutable statement version.
     */
    @GetMapping("/instructor/payout-statements/{statementId}")
    public ResponseEntity<PayoutStatementResponse> getStatement(
            @PathVariable Integer statementId,
            Authentication authentication) {

        User currentUser = statementService.resolveUser(authentication);
        return ResponseEntity.ok(statementService.getStatement(currentUser, statementId));
    }

    /**
     * GET /api/instructor/payout-statements/{statementId}/versions
     * Returns all immutable versions (v1, v2, ...) in the statement's period series (DR-PY06).
     */
    @GetMapping("/instructor/payout-statements/{statementId}/versions")
    public ResponseEntity<List<PayoutStatementResponse>> getStatementVersions(
            @PathVariable Integer statementId,
            Authentication authentication) {

        User currentUser = statementService.resolveUser(authentication);
        return ResponseEntity.ok(statementService.getStatementVersions(currentUser, statementId));
    }

    /**
     * POST /api/instructor/payout-statements/{statementId}/correct
     * DR-PY06: Issues a new immutable correction version (vN+1) superseding vN.
     */
    @PostMapping("/instructor/payout-statements/{statementId}/correct")
    public ResponseEntity<PayoutStatementResponse> correctStatement(
            @PathVariable Integer statementId,
            @RequestBody PayoutStatementCorrectionRequest request,
            Authentication authentication) {

        User currentUser = statementService.resolveUser(authentication);
        PayoutStatementResponse corrected = statementService.correctStatement(currentUser, statementId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(corrected);
    }

    /**
     * GET /api/instructor/payout-statements/{statementId}/pdf
     * Downloads the immutable payout & TDS statement rendered as PDF.
     */
    @GetMapping(value = "/instructor/payout-statements/{statementId}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadStatementPdf(
            @PathVariable Integer statementId,
            Authentication authentication) {

        User currentUser = statementService.resolveUser(authentication);
        StatementPdfDownload pdf = statementService.renderStatementPdf(currentUser, statementId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + pdf.filename() + "\"")
                .header("X-Statement-SHA256", pdf.sha256Digest())
                .body(pdf.pdfBytes());
    }
}
