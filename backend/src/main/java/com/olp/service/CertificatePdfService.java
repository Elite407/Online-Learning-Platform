package com.olp.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.olp.dto.CertificateResponse;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;

/**
 * Generates downloadable, branded PDF completion certificates with an embedded
 * QR verification code (Issue #314, FR-S10).
 */
@Service
public class CertificatePdfService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("MMMM dd, yyyy");

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendBaseUrl = "http://localhost:3000";

    public byte[] renderCertificatePdf(CertificateResponse certificate) {
        if (certificate == null || certificate.getCertificateCode() == null) {
            throw new IllegalArgumentException("Certificate details are required to render PDF");
        }

        PDRectangle landscapeA4 = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
        try (PDDocument doc = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            PDPage page = new PDPage(landscapeA4);
            doc.addPage(page);

            float width = landscapeA4.getWidth();
            float height = landscapeA4.getHeight();

            PDType1Font boldFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font regularFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDType1Font italicFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE);

            String studentName = nonBlank(certificate.getStudentName(), "Valued Learner");
            String courseTitle = nonBlank(certificate.getCourseTitle(), "Online Course");
            String issuedText = certificate.getIssuedAt() != null
                    ? certificate.getIssuedAt().format(DATE_FORMAT)
                    : "Completed";
            String baseUrl = (frontendBaseUrl != null ? frontendBaseUrl : "http://localhost:3000").replaceAll("/+$", "");
            String verifyUrl = baseUrl + "/certificates/verify?code=" + certificate.getCertificateCode();

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                // Outer & inner decorative borders
                cs.setStrokingColor(new Color(30, 58, 138));
                cs.setLineWidth(4f);
                cs.addRect(28, 28, width - 56, height - 56);
                cs.stroke();

                cs.setStrokingColor(new Color(217, 119, 6));
                cs.setLineWidth(1.5f);
                cs.addRect(38, 38, width - 76, height - 76);
                cs.stroke();

                // Header
                drawCenteredText(cs, boldFont, 14, new Color(30, 58, 138),
                        "ONLINE LEARNING PLATFORM", width, height - 90);
                drawCenteredText(cs, boldFont, 30, new Color(17, 24, 39),
                        "CERTIFICATE OF COMPLETION", width, height - 135);

                // Body
                drawCenteredText(cs, italicFont, 14, new Color(75, 85, 99),
                        "This is to certify that", width, height - 195);
                drawCenteredText(cs, boldFont, 26, new Color(30, 58, 138),
                        studentName, width, height - 235);
                drawCenteredText(cs, italicFont, 14, new Color(75, 85, 99),
                        "has successfully completed the course", width, height - 280);
                drawCenteredText(cs, boldFont, 20, new Color(17, 24, 39),
                        courseTitle, width, height - 318);

                // Metadata footer (left)
                cs.beginText();
                cs.setFont(regularFont, 11);
                cs.setNonStrokingColor(new Color(55, 65, 81));
                cs.newLineAtOffset(72, 115);
                cs.showText("Issued On: " + issuedText);
                cs.newLineAtOffset(0, -18);
                cs.showText("Certificate ID: " + certificate.getCertificateCode());
                cs.newLineAtOffset(0, -18);
                cs.showText("Verify at: " + verifyUrl);
                cs.endText();

                // QR code (bottom right)
                BufferedImage qrImage = generateQrCode(verifyUrl, 140, 140);
                PDImageXObject pdImage = LosslessFactory.createFromImage(doc, qrImage);
                cs.drawImage(pdImage, width - 190, 68, 110, 110);
            }

            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate certificate PDF", e);
        }
    }

    private BufferedImage generateQrCode(String content, int width, int height) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(content, BarcodeFormat.QR_CODE, width, height);
            return MatrixToImageWriter.toBufferedImage(matrix);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to render certificate QR code", e);
        }
    }

    private void drawCenteredText(
            PDPageContentStream cs,
            PDType1Font font,
            float fontSize,
            Color color,
            String text,
            float pageWidth,
            float y) throws IOException {
        String safe = text != null ? text : "";
        float textWidth = font.getStringWidth(safe) / 1000f * fontSize;
        float startX = Math.max(60f, (pageWidth - textWidth) / 2f);
        cs.beginText();
        cs.setFont(font, fontSize);
        cs.setNonStrokingColor(color);
        cs.newLineAtOffset(startX, y);
        cs.showText(safe);
        cs.endText();
    }

    private String nonBlank(String value, String fallback) {
        return value != null && !value.isBlank() ? value.trim() : fallback;
    }
}
