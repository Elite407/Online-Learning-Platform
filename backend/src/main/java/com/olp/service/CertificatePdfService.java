package com.olp.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageConfig;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.olp.dto.CertificateResponse;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;

/**
 * Generates downloadable, branded PDF completion certificates with an embedded
 * QR verification code (Issue #314, FR-S10).
 */
@Service
public class CertificatePdfService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("MMMM dd, yyyy");

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendBaseUrl = "http://localhost:3000";

    @Value("${app.jwt.secret:}")
    private String signingSecret;

    public CertificatePdfService() {}

    public CertificatePdfService(String signingSecret) {
        this.signingSecret = signingSecret;
    }

    /**
     * Computes a deterministic HMAC-SHA256 (or SHA-256 fallback) digital signature fingerprint
     * for the given certificate metadata.
     */
    public String computeDigitalSignature(CertificateResponse certificate) {
        if (certificate == null || certificate.getCertificateCode() == null) {
            throw new IllegalArgumentException("Certificate details are required to compute digital signature");
        }
        String payload = String.join("|",
                certificate.getCertificateCode().trim(),
                String.valueOf(certificate.getStudentId()),
                String.valueOf(certificate.getCourseId()),
                certificate.getIssuedAt() != null ? certificate.getIssuedAt().toString() : "");
        try {
            byte[] digest;
            if (signingSecret != null && !signingSecret.isBlank()) {
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
                digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            } else {
                digest = MessageDigest.getInstance("SHA-256")
                        .digest(payload.getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(digest).toUpperCase();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute certificate digital signature", e);
        }
    }

    public byte[] renderCertificatePdf(CertificateResponse certificate) {
        if (certificate == null || certificate.getCertificateCode() == null) {
            throw new IllegalArgumentException("Certificate details are required to render PDF");
        }

        String digitalSignature = computeDigitalSignature(certificate);
        String shortSig = digitalSignature.substring(0, Math.min(16, digitalSignature.length()));

        PDRectangle landscapeA4 = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
        try (PDDocument doc = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            PDPage page = new PDPage(landscapeA4);
            doc.addPage(page);

            PDDocumentInformation info = doc.getDocumentInformation();
            info.setTitle("Course Completion Certificate - " + certificate.getCertificateCode());
            info.setAuthor("Focotech Learning Platform");
            info.setCreator("OLP CertificatePdfService");
            info.setCustomMetadataValue("CertificateCode", certificate.getCertificateCode());
            info.setCustomMetadataValue("DigitalSignatureSHA256", digitalSignature);

            float width = landscapeA4.getWidth();
            float height = landscapeA4.getHeight();

            PDType1Font serifRegular = new PDType1Font(Standard14Fonts.FontName.TIMES_ROMAN);
            PDType1Font serifItalic = new PDType1Font(Standard14Fonts.FontName.TIMES_ITALIC);
            PDType1Font sansBold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

            String studentName = sanitizeWinAnsi(nonBlank(certificate.getStudentName(), "Valued Learner"));
            String courseTitle = sanitizeWinAnsi(nonBlank(certificate.getCourseTitle(), "Online Course"));
            String issuedText = certificate.getIssuedAt() != null
                    ? certificate.getIssuedAt().format(DATE_FORMAT).toUpperCase()
                    : "COMPLETED";
            String credentialStatus = sanitizeWinAnsi(nonBlank(certificate.getStatus(), "VERIFIED").toUpperCase());
            String certCode = sanitizeWinAnsi(certificate.getCertificateCode());
            String baseUrl = (frontendBaseUrl != null ? frontendBaseUrl : "http://localhost:3000").replaceAll("/+$", "");
            String verifyUrl = baseUrl + "/certificates/verify?code=" + certCode;

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                // Soft ivory paper background
                cs.setNonStrokingColor(new Color(252, 250, 244));
                cs.addRect(0, 0, width, height);
                cs.fill();

                // Subtle concentric rosette watermark behind content
                drawGuillocheWatermark(cs, width / 2f, height / 2f + 12f);

                // Outer crisp charcoal/black border & inner champagne-gold border
                cs.setStrokingColor(new Color(17, 24, 39));
                cs.setLineWidth(6f);
                cs.addRect(18, 18, width - 36, height - 36);
                cs.stroke();

                cs.setStrokingColor(new Color(200, 189, 142));
                cs.setLineWidth(3.5f);
                cs.addRect(32, 32, width - 64, height - 64);
                cs.stroke();

                cs.setStrokingColor(new Color(224, 217, 186));
                cs.setLineWidth(0.75f);
                cs.addRect(38, 38, width - 76, height - 76);
                cs.stroke();

                // Header
                drawCenteredText(cs, serifRegular, 24f, new Color(31, 41, 55),
                        "FOCOTECH LEARNING PLATFORM", width, 505f);
                drawCenteredText(cs, serifRegular, 11.5f, new Color(107, 114, 128),
                        "CERTIFICATE OF COMPLETION", width, 480f);

                // Certification body
                drawCenteredText(cs, serifItalic, 13f, new Color(75, 85, 99),
                        "This is to certify that on", width, 428f);
                drawCenteredText(cs, sansBold, 11.5f, new Color(17, 24, 39),
                        issuedText, width, 407f);

                float nameFontSize = fitFontSize(serifRegular, studentName, 36f, 22f, width - 160f);
                drawCenteredText(cs, serifRegular, nameFontSize, new Color(17, 24, 39),
                        studentName, width, 352f);

                drawCenteredText(cs, serifItalic, 13f, new Color(75, 85, 99),
                        "Diligently and with merit completed training in", width, 314f);

                drawWrappedCenteredCourseTitle(cs, serifRegular, 15.5f, new Color(31, 41, 55),
                        courseTitle.toUpperCase(), width, width - 220f, 285f, 20f);

                // Three-column metadata row (Status | Certificate ID | HMAC-SHA256)
                float col1X = width * 0.22f;
                float col2X = width * 0.50f;
                float col3X = width * 0.78f;

                drawCenteredTextAt(cs, sansBold, 10.5f, new Color(17, 24, 39), credentialStatus, col1X, 206f);
                drawCenteredTextAt(cs, serifItalic, 10.5f, new Color(75, 85, 99), "Credential Status", col1X, 188f);

                drawCenteredTextAt(cs, sansBold, 10.5f, new Color(17, 24, 39), certCode, col2X, 206f);
                drawCenteredTextAt(cs, serifItalic, 10.5f, new Color(75, 85, 99), "Certificate ID", col2X, 188f);

                drawCenteredTextAt(cs, sansBold, 10.5f, new Color(17, 24, 39), shortSig, col3X, 206f);
                drawCenteredTextAt(cs, serifItalic, 10.5f, new Color(75, 85, 99), "Digital Signature (HMAC-SHA256)", col3X, 188f);

                // Bottom-left issuer emblem & details
                drawIssuerBlock(cs, serifRegular, serifItalic, certCode);

                // Bottom-center QR verification code
                float qrSize = 84f;
                BufferedImage qrImage = generateQrCode(verifyUrl, 168, 168);
                PDImageXObject pdImage = LosslessFactory.createFromImage(doc, qrImage);
                cs.drawImage(pdImage, (width - qrSize) / 2f, 54f, qrSize, qrSize);

                // Bottom-right handwritten signature & director attribution
                drawSignatureBlock(cs, sansBold, serifItalic);
            }

            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate certificate PDF", e);
        }
    }

    private void drawGuillocheWatermark(PDPageContentStream cs, float cx, float cy) throws IOException {
        cs.saveGraphicsState();
        cs.setStrokingColor(new Color(246, 243, 232));
        cs.setLineWidth(0.75f);
        int petals = 18;
        float rx = 215f;
        float ry = 105f;
        for (int i = 0; i < petals; i++) {
            double angle = Math.PI * i / petals;
            drawRotatedEllipse(cs, cx, cy, rx, ry, angle);
        }
        drawCircle(cs, cx, cy, 130f);
        drawCircle(cs, cx, cy, 175f);
        drawCircle(cs, cx, cy, 220f);
        cs.restoreGraphicsState();
    }

    private void drawRotatedEllipse(
            PDPageContentStream cs, float cx, float cy, float rx, float ry, double angle) throws IOException {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        int steps = 48;
        for (int s = 0; s <= steps; s++) {
            double t = 2.0 * Math.PI * s / steps;
            double ex = rx * Math.cos(t);
            double ey = ry * Math.sin(t);
            float px = cx + (float) (ex * cos - ey * sin);
            float py = cy + (float) (ex * sin + ey * cos);
            if (s == 0) {
                cs.moveTo(px, py);
            } else {
                cs.lineTo(px, py);
            }
        }
        cs.closeAndStroke();
    }

    private void drawCircle(PDPageContentStream cs, float cx, float cy, float radius) throws IOException {
        drawRotatedEllipse(cs, cx, cy, radius, radius, 0.0);
    }

    private void drawIssuerBlock(
            PDPageContentStream cs,
            PDType1Font serifRegular,
            PDType1Font serifItalic,
            String certCode) throws IOException {
        float leftX = 64f;

        // Framed emblem badge matching bottom-left reference aesthetic
        cs.setStrokingColor(new Color(147, 197, 253));
        cs.setLineWidth(0.9f);
        cs.addRect(leftX, 114f, 82f, 24f);
        cs.stroke();

        cs.setNonStrokingColor(new Color(30, 64, 175));
        drawCircleFill(cs, leftX + 14f, 126f, 6.5f);
        cs.setStrokingColor(new Color(252, 250, 244));
        cs.setLineWidth(1.2f);
        cs.moveTo(leftX + 10f, 125f);
        cs.curveTo(leftX + 13f, 129f, leftX + 16f, 123f, leftX + 19f, 127f);
        cs.stroke();

        cs.beginText();
        cs.setFont(serifRegular, 14f);
        cs.setNonStrokingColor(new Color(55, 65, 81));
        cs.newLineAtOffset(leftX + 27f, 121f);
        cs.showText("OLP");
        cs.endText();

        cs.beginText();
        cs.setFont(serifItalic, 9.5f);
        cs.setNonStrokingColor(new Color(55, 65, 81));
        cs.newLineAtOffset(leftX, 98f);
        cs.showText("Focotech Online Learning Platform");
        cs.newLineAtOffset(0, -13f);
        cs.showText("Verify: /certificates/verify?code=" + sanitizeWinAnsi(certCode));
        cs.newLineAtOffset(0, -13f);
        cs.showText("Platform completion certificate (non-accredited)");
        cs.endText();
    }

    private void drawCircleFill(PDPageContentStream cs, float cx, float cy, float r) throws IOException {
        float k = 0.55228475f * r;
        cs.moveTo(cx + r, cy);
        cs.curveTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r);
        cs.curveTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy);
        cs.curveTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r);
        cs.curveTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy);
        cs.fill();
    }

    private void drawSignatureBlock(
            PDPageContentStream cs,
            PDType1Font sansBold,
            PDType1Font serifItalic) throws IOException {
        // Expressive handwritten ink signature on left of director block
        float sx = 508f;
        float sy = 64f;
        cs.setStrokingColor(new Color(17, 24, 39));
        cs.setLineWidth(1.5f);

        // Tall initial flourish ("A / W" style loop + sweeping downstroke)
        cs.moveTo(sx + 6f, sy + 28f);
        cs.curveTo(sx + 4f, sy + 46f, sx + 14f, sy + 18f, sx + 10f, sy + 2f);
        cs.curveTo(sx + 16f, sy + 18f, sx + 22f, sy + 32f, sx + 22f, sy + 8f);
        cs.curveTo(sx + 26f, sy + 22f, sx + 30f, sy + 28f, sx + 32f, sy + 12f);
        cs.stroke();

        // Flowing cursive surname stroke
        cs.moveTo(sx + 44f, sy + 28f);
        cs.curveTo(sx + 54f, sy + 48f, sx + 36f, sy + 28f, sx + 48f, sy + 22f);
        cs.curveTo(sx + 62f, sy + 16f, sx + 40f, sy + 4f, sx + 36f, sy + 10f);
        cs.curveTo(sx + 46f, sy + 16f, sx + 56f, sy + 18f, sx + 64f, sy + 12f);
        cs.curveTo(sx + 68f, sy + 22f, sx + 74f, sy + 18f, sx + 82f, sy + 14f);
        cs.curveTo(sx + 86f, sy + 20f, sx + 92f, sy + 15f, sx + 98f, sy + 21f);
        cs.stroke();

        // Director attribution to the right of the signature
        float textX = 618f;
        cs.beginText();
        cs.setFont(sansBold, 10f);
        cs.setNonStrokingColor(new Color(17, 24, 39));
        cs.newLineAtOffset(textX, 101f);
        cs.showText("ACADEMIC DIRECTOR");
        cs.endText();

        cs.beginText();
        cs.setFont(serifItalic, 10.5f);
        cs.setNonStrokingColor(new Color(55, 65, 81));
        cs.newLineAtOffset(textX, 85f);
        cs.showText("Director");
        cs.endText();

        cs.beginText();
        cs.setFont(serifItalic, 8.2f);
        cs.setNonStrokingColor(new Color(75, 85, 99));
        cs.newLineAtOffset(textX, 70f);
        cs.showText("FOCOTECH LEARNING PLATFORM");
        cs.endText();
    }

    private BufferedImage generateQrCode(String content, int width, int height) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(content, BarcodeFormat.QR_CODE, width, height);
            MatrixToImageConfig config = new MatrixToImageConfig(0xFF111827, 0xFFFCFAF4);
            return MatrixToImageWriter.toBufferedImage(matrix, config);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to render certificate QR code", e);
        }
    }

    private float fitFontSize(PDType1Font font, String text, float maxSize, float minSize, float maxWidth)
            throws IOException {
        float size = maxSize;
        while (size > minSize && (font.getStringWidth(text) / 1000f * size) > maxWidth) {
            size -= 1.5f;
        }
        return size;
    }

    private void drawWrappedCenteredCourseTitle(
            PDPageContentStream cs,
            PDType1Font font,
            float fontSize,
            Color color,
            String text,
            float pageWidth,
            float maxWidth,
            float startY,
            float lineHeight) throws IOException {
        String safe = sanitizeWinAnsi(text);
        if ((font.getStringWidth(safe) / 1000f * fontSize) <= maxWidth) {
            drawCenteredText(cs, font, fontSize, color, safe, pageWidth, startY);
            return;
        }
        String[] words = safe.split("\\s+");
        StringBuilder first = new StringBuilder();
        StringBuilder second = new StringBuilder();
        for (String w : words) {
            String candidate = first.isEmpty() ? w : first + " " + w;
            if ((font.getStringWidth(candidate) / 1000f * fontSize) <= maxWidth && second.isEmpty()) {
                first.append(first.isEmpty() ? "" : " ").append(w);
            } else {
                second.append(second.isEmpty() ? "" : " ").append(w);
            }
        }
        drawCenteredText(cs, font, fontSize, color, first.toString(), pageWidth, startY);
        if (!second.isEmpty()) {
            float secondSize = fitFontSize(font, second.toString(), fontSize, 11f, maxWidth);
            drawCenteredText(cs, font, secondSize, color, second.toString(), pageWidth, startY - lineHeight);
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
        drawCenteredTextAt(cs, font, fontSize, color, text, pageWidth / 2f, y);
    }

    private void drawCenteredTextAt(
            PDPageContentStream cs,
            PDType1Font font,
            float fontSize,
            Color color,
            String text,
            float centerX,
            float y) throws IOException {
        String safe = sanitizeWinAnsi(text);
        float textWidth = font.getStringWidth(safe) / 1000f * fontSize;
        float startX = Math.max(48f, centerX - textWidth / 2f);
        cs.beginText();
        cs.setFont(font, fontSize);
        cs.setNonStrokingColor(color);
        cs.newLineAtOffset(startX, y);
        cs.showText(safe);
        cs.endText();
    }

    private String sanitizeWinAnsi(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch >= 32 && ch <= 255) {
                sb.append(ch);
            } else {
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    private String nonBlank(String value, String fallback) {
        return value != null && !value.isBlank() ? value.trim() : fallback;
    }
}
