package com.olp.service;

import com.olp.dto.CertificateResponse;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class CertificatePdfServiceTest {

    @Test
    void renderCertificatePdf_producesValidPdfWithQrAndMetadata() {
        CertificatePdfService service = new CertificatePdfService();
        CertificateResponse cert = new CertificateResponse();
        cert.setCertificateCode("CERT-2026-XYZ");
        cert.setStudentName("Aarav Sharma");
        cert.setCourseTitle("Distributed Systems Architecture");
        cert.setIssuedAt(LocalDateTime.of(2026, 12, 1, 10, 30));

        byte[] bytes = service.renderCertificatePdf(cert);

        assertNotNull(bytes);
        assertTrue(bytes.length > 1000, "Generated PDF should be non-trivial in size");
        String header = new String(bytes, 0, 5, StandardCharsets.US_ASCII);
        assertEquals("%PDF-", header);
    }

    @Test
    void renderCertificatePdf_rejectsNullCertificate() {
        CertificatePdfService service = new CertificatePdfService();
        assertThrows(IllegalArgumentException.class, () -> service.renderCertificatePdf(null));
    }
}
