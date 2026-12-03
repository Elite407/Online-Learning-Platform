package com.olp.service;

import com.olp.controller.CertificateController;
import com.olp.controller.StudentCertificateController;
import com.olp.dto.CertificateResponse;
import com.olp.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CertificatePdfServiceTest {

    private CertificateResponse sampleCertificate() {
        CertificateResponse cert = new CertificateResponse();
        cert.setId(10);
        cert.setCourseId(1);
        cert.setCourseTitle("Web Development Fundamentals");
        cert.setStudentId(4);
        cert.setStudentName("Alice Johnson");
        cert.setCertificateCode("OLP-1-4-ABCD1234");
        cert.setIssuedAt(LocalDateTime.of(2026, 12, 3, 15, 0));
        cert.setVerificationUrl("/api/certificates/verify/OLP-1-4-ABCD1234");
        return cert;
    }

    @Test
    void renderCertificatePdf_producesValidPdfBytes() {
        CertificatePdfService service = new CertificatePdfService("test-secret-key-for-hmac-signing");
        byte[] pdf = service.renderCertificatePdf(sampleCertificate());

        assertNotNull(pdf);
        assertTrue(pdf.length > 500, "Generated PDF should not be empty");
        String header = new String(pdf, 0, 5, StandardCharsets.US_ASCII);
        assertEquals("%PDF-", header);
    }

    @Test
    void computeDigitalSignature_isDeterministicAndSensitiveToChanges() {
        CertificatePdfService service = new CertificatePdfService("test-secret-key-for-hmac-signing");
        CertificateResponse cert = sampleCertificate();

        String sig1 = service.computeDigitalSignature(cert);
        String sig2 = service.computeDigitalSignature(cert);
        assertEquals(64, sig1.length());
        assertEquals(sig1, sig2);

        cert.setCertificateCode("OLP-1-4-TAMPERED");
        String sigTampered = service.computeDigitalSignature(cert);
        assertNotEquals(sig1, sigTampered);
    }

    @Test
    void renderCertificatePdf_nullThrowsIllegalArgument() {
        CertificatePdfService service = new CertificatePdfService();
        assertThrows(IllegalArgumentException.class, () -> service.renderCertificatePdf(null));
    }

    @Test
    void studentAndPublicControllers_returnApplicationPdf() {
        CourseCompletionService completionService = mock(CourseCompletionService.class);
        CertificatePdfService pdfService = new CertificatePdfService("test-secret");
        CertificateResponse cert = sampleCertificate();

        User student = new User();
        student.setId(4);
        student.setRole("student");
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(student, null);

        when(completionService.getStudentCertificate(student, 10)).thenReturn(cert);
        when(completionService.verifyCertificate("OLP-1-4-ABCD1234")).thenReturn(cert);

        StudentCertificateController studentCtrl = new StudentCertificateController(completionService);
        studentCtrl.setCertificatePdfService(pdfService);
        ResponseEntity<byte[]> studentRes = studentCtrl.downloadCertificatePdf(10, auth);
        assertEquals(HttpStatus.OK, studentRes.getStatusCode());
        assertEquals(MediaType.APPLICATION_PDF, studentRes.getHeaders().getContentType());
        assertNotNull(studentRes.getBody());

        CertificateController publicCtrl = new CertificateController(completionService, pdfService);
        ResponseEntity<byte[]> publicRes = publicCtrl.downloadCertificatePdf("OLP-1-4-ABCD1234");
        assertEquals(HttpStatus.OK, publicRes.getStatusCode());
        assertEquals(MediaType.APPLICATION_PDF, publicRes.getHeaders().getContentType());
        assertNotNull(publicRes.getBody());
    }
}
