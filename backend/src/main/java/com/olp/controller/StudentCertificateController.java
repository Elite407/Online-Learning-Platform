package com.olp.controller;

import com.olp.dto.CertificateResponse;
import com.olp.dto.CompletionEvaluationResult;
import com.olp.entity.User;
import com.olp.service.CertificatePdfService;
import com.olp.service.CourseCompletionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller for student course completion verification, certificate claiming, and certificate records
 * (FR-S77, FR-S78, FR-S79, DR-02, DR-03, DR-ED01, DR-ED02).
 */
@RestController
@RequestMapping("/api/student")
@PreAuthorize("hasRole('student') or hasRole('instructor') or hasRole('admin')")
public class StudentCertificateController {

    private final CourseCompletionService courseCompletionService;
    private CertificatePdfService certificatePdfService;

    public StudentCertificateController(CourseCompletionService courseCompletionService) {
        this.courseCompletionService = courseCompletionService;
    }

    @Autowired(required = false)
    public void setCertificatePdfService(CertificatePdfService certificatePdfService) {
        this.certificatePdfService = certificatePdfService;
    }

    private User resolveUser(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof User user)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "User is not authenticated");
        }
        return user;
    }

    @GetMapping("/courses/{courseId}/completion-status")
    public ResponseEntity<CompletionEvaluationResult> getCompletionStatus(
            @PathVariable Integer courseId,
            Authentication authentication) {
        User user = resolveUser(authentication);
        return ResponseEntity.ok(courseCompletionService.getStudentCompletionStatus(user, courseId));
    }

    @PostMapping("/courses/{courseId}/certificate/claim")
    public ResponseEntity<CertificateResponse> claimCertificate(
            @PathVariable Integer courseId,
            Authentication authentication) {
        User user = resolveUser(authentication);
        CertificateResponse certificate = courseCompletionService.issueCertificate(user.getId(), courseId);
        return ResponseEntity.status(HttpStatus.CREATED).body(certificate);
    }

    @GetMapping("/certificates")
    public ResponseEntity<List<CertificateResponse>> getMyCertificates(Authentication authentication) {
        User user = resolveUser(authentication);
        return ResponseEntity.ok(courseCompletionService.getStudentCertificates(user));
    }

    @GetMapping("/certificates/{certificateId}")
    public ResponseEntity<CertificateResponse> getCertificateDetails(
            @PathVariable Integer certificateId,
            Authentication authentication) {
        User user = resolveUser(authentication);
        return ResponseEntity.ok(courseCompletionService.getStudentCertificate(user, certificateId));
    }

    @GetMapping("/certificates/{certificateId}/pdf")
    public ResponseEntity<byte[]> downloadCertificatePdf(
            @PathVariable Integer certificateId,
            Authentication authentication) {
        User user = resolveUser(authentication);
        CertificateResponse cert = courseCompletionService.getStudentCertificate(user, certificateId);
        CertificatePdfService pdfService = certificatePdfService != null
                ? certificatePdfService
                : new CertificatePdfService();
        byte[] pdfBytes = pdfService.renderCertificatePdf(cert);

        String filename = "certificate-" + (cert.getCertificateCode() != null ? cert.getCertificateCode() : certificateId) + ".pdf";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build());
        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }
}
