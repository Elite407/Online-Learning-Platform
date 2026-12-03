package com.olp.controller;

import com.olp.dto.CertificateResponse;
import com.olp.service.CertificatePdfService;
import com.olp.service.CourseCompletionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Public controller for certificate verification (DR-02) and PDF download (FR-S10).
 * Enables learners, employers, and educational institutions to verify and download issued completion credentials.
 */
@RestController
@RequestMapping("/api/certificates")
public class CertificateController {

    private final CourseCompletionService courseCompletionService;
    private final CertificatePdfService certificatePdfService;

    @Autowired
    public CertificateController(
            CourseCompletionService courseCompletionService,
            @Autowired(required = false) CertificatePdfService certificatePdfService) {
        this.courseCompletionService = courseCompletionService;
        this.certificatePdfService = certificatePdfService != null ? certificatePdfService : new CertificatePdfService();
    }

    public CertificateController(CourseCompletionService courseCompletionService) {
        this(courseCompletionService, new CertificatePdfService());
    }

    /**
     * GET /api/certificates/verify/{certificateCode}
     * DR-02: Public endpoint to verify an issued certificate by its unique code.
     */
    @GetMapping("/verify/{certificateCode}")
    public ResponseEntity<CertificateResponse> verifyCertificatePath(@PathVariable String certificateCode) {
        CertificateResponse response = courseCompletionService.verifyCertificate(certificateCode);
        return ResponseEntity.ok(response);
    }

    /**
     * GET /api/certificates/{certificateCode}
     * Direct alias for certificate verification.
     */
    @GetMapping("/{certificateCode:[A-Za-z0-9\\-]+}")
    public ResponseEntity<CertificateResponse> getCertificateByCode(@PathVariable String certificateCode) {
        CertificateResponse response = courseCompletionService.verifyCertificate(certificateCode);
        return ResponseEntity.ok(response);
    }

    /**
     * GET /api/certificates/verify?code=...
     * Query-parameter variant of public certificate verification.
     */
    @GetMapping("/verify")
    public ResponseEntity<CertificateResponse> verifyCertificateQuery(@RequestParam("code") String code) {
        CertificateResponse response = courseCompletionService.verifyCertificate(code);
        return ResponseEntity.ok(response);
    }

    /**
     * GET /api/certificates/{certificateCode}/download
     * FR-S10 / Issue #314: Download formatted PDF certificate with embedded QR verification code.
     */
    @GetMapping("/{certificateCode:[A-Za-z0-9\\-]+}/download")
    public ResponseEntity<byte[]> downloadCertificatePdf(@PathVariable String certificateCode) {
        CertificateResponse cert = courseCompletionService.verifyCertificate(certificateCode);
        byte[] pdfBytes = certificatePdfService.renderCertificatePdf(cert);
        String safeCode = cert.getCertificateCode().replaceAll("[^A-Za-z0-9_-]", "");
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"certificate-" + safeCode + ".pdf\"")
                .body(pdfBytes);
    }
}
