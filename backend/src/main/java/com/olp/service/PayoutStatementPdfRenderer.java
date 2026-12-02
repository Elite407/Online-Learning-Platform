package com.olp.service;

import com.olp.dto.PayoutStatementResponse;
import com.olp.dto.StatementCourseLineItemDto;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Step 64 / FR-I72 — Renders immutable Instructor Payout & TDS Statements into multi-page PDF
 * using Apache PDFBox 3.x (showing gross, commission, FR-A25 TDS/GST rates, net amount, and DR-PY06 version info).
 */
@Component
public class PayoutStatementPdfRenderer {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final float MARGIN = 44f;
    private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
    private static final float CONTENT_WIDTH = PAGE_WIDTH - (2 * MARGIN);

    public byte[] renderPdf(PayoutStatementResponse statement) {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            PDType1Font fontRegular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDType1Font fontBold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

            PdfCursor cursor = new PdfCursor(document, fontRegular, fontBold);

            // Title & Version Header
            String title = "INSTRUCTOR PAYOUT & TDS STATEMENT";
            cursor.writeLine(title, fontBold, 15, 20);
            String versionBadge = "Version v" + safeInt(statement.getVersionNumber())
                    + " | Status: " + safeStr(statement.getStatus())
                    + (statement.getSupersedesStatementId() != null
                    ? " (Correction superseding statement #" + statement.getSupersedesStatementId() + ")"
                    : " (Original Issue)");
            cursor.writeLine(versionBadge, fontBold, 9.5f, 14);
            cursor.drawRule();

            // Statement Metadata & Tax Identity
            cursor.writeSectionHeading("1. Statement & Tax Identity");
            cursor.writeKeyValue("Statement Number", safeStr(statement.getStatementNumber()));
            cursor.writeKeyValue("Statement Period", safeStr(statement.getPeriodLabel())
                    + " (" + formatDate(statement.getPeriodStart()) + " to " + formatDate(statement.getPeriodEnd()) + ")");
            cursor.writeKeyValue("Period Type", safeStr(statement.getPeriodType()));
            cursor.writeKeyValue("Issued At", formatTs(statement.getIssuedAt())
                    + " by " + safeStr(statement.getIssuedByName()));
            cursor.writeKeyValue("Instructor", safeStr(statement.getInstructorName())
                    + " (" + safeStr(statement.getInstructorEmail()) + ")");
            cursor.writeKeyValue("Tax Identity (PAN)",
                    statement.getMaskedPan() != null ? statement.getMaskedPan() : "Not configured");
            cursor.writeKeyValue("Payout Destination",
                    statement.getMaskedPayoutAccount() != null ? statement.getMaskedPayoutAccount() : "Not configured");
            cursor.writeKeyValue("Currency", safeStr(statement.getCurrency()));

            if (statement.getCorrectionReason() != null && !statement.getCorrectionReason().isBlank()) {
                cursor.writeKeyValue("Correction Reason", statement.getCorrectionReason());
            }

            cursor.spacer(8);
            cursor.drawRule();

            // Financial & TDS Summary (FR-I72 & FR-A25)
            cursor.writeSectionHeading("2. Financial & TDS Summary (Admin-Configured FR-A25 Rates)");
            String cur = safeStr(statement.getCurrency());
            cursor.writeSummaryRow("Gross Sales (Confirmed FR-PG04 Payments)", formatMoney(cur, statement.getGrossSales()), false);
            cursor.writeSummaryRow("Less: Refunds", "-" + formatMoney(cur, statement.getRefundsAmount()), false);
            cursor.writeSummaryRow("Net Sales", formatMoney(cur, statement.getNetSales()), true);
            cursor.writeSummaryRow("Less: Platform Base Commission (Rate: " + formatPct(statement.getCommissionRate()) + ")",
                    "-" + formatMoney(cur, statement.getBaseCommission()), false);
            cursor.writeSummaryRow("Less: Commission GST (FR-A25 Rate: " + formatPct(statement.getCommissionGstRate()) + ")",
                    "-" + formatMoney(cur, statement.getCommissionGstAmount()), false);
            cursor.writeSummaryRow("Total Commission & Commission Tax",
                    "-" + formatMoney(cur, statement.getTotalCommission()), false);
            cursor.writeSummaryRow("Gross Instructor Royalty", formatMoney(cur, statement.getGrossRoyalty()), true);
            cursor.writeSummaryRow("Less: TDS / Withholding Tax (FR-A25 Rate: " + formatPct(statement.getTdsRate()) + ")",
                    "-" + formatMoney(cur, statement.getTdsAmount()), false);
            if (statement.getAdjustmentAmount() != null && statement.getAdjustmentAmount().compareTo(BigDecimal.ZERO) != 0) {
                String sign = statement.getAdjustmentAmount().signum() > 0 ? "+" : "";
                cursor.writeSummaryRow("Correction Adjustment", sign + formatMoney(cur, statement.getAdjustmentAmount()), false);
            }
            cursor.drawThinRule();
            cursor.writeSummaryRow("NET PAYABLE AMOUNT", formatMoney(cur, statement.getNetPayableAmount()), true);
            cursor.spacer(6);
            cursor.writeKeyValue("Confirmed Transactions", String.valueOf(safeInt(statement.getConfirmedTransactionsCount())));
            cursor.writeKeyValue("Payouts Settled in Period",
                    safeInt(statement.getPayoutsCount()) + " (" + formatMoney(cur, statement.getPaidOutInPeriod()) + ")");

            // Per-Course Breakdown
            cursor.spacer(10);
            cursor.drawRule();
            cursor.writeSectionHeading("3. Per-Course Breakdown");
            List<StatementCourseLineItemDto> items = statement.getCourseLineItems();
            if (items == null || items.isEmpty()) {
                cursor.writeLine("No confirmed sales transactions recorded in this statement period.", fontRegular, 9.5f, 14);
            } else {
                cursor.writeTableHeader();
                for (StatementCourseLineItemDto item : items) {
                    cursor.writeCourseRow(item);
                }
            }

            // Immutability & Audit Footer (DR-PY06)
            cursor.spacer(12);
            cursor.drawRule();
            cursor.writeSectionHeading("4. Immutability & Compliance Attestation (DR-PY06)");
            cursor.writeLine(
                    "This payout & TDS statement is immutable once issued. Any correction is issued as a new",
                    fontRegular, 8.5f, 12);
            cursor.writeLine(
                    "numbered version referencing this record. Tax rates reflect admin-configured FR-A25 policies at issuance.",
                    fontRegular, 8.5f, 12);
            cursor.writeKeyValue("SHA-256 Digest", safeStr(statement.getSha256Digest()));
            cursor.writeKeyValue("Series Key", safeStr(statement.getStatementSeriesKey()));

            cursor.close();
            document.save(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to render payout statement PDF.", ex);
        }
    }

    private static class PdfCursor {
        private final PDDocument document;
        private final PDType1Font fontRegular;
        private final PDType1Font fontBold;
        private PDPageContentStream stream;
        private float y;

        PdfCursor(PDDocument document, PDType1Font fontRegular, PDType1Font fontBold) throws IOException {
            this.document = document;
            this.fontRegular = fontRegular;
            this.fontBold = fontBold;
            newPage();
        }

        private void newPage() throws IOException {
            if (stream != null) {
                stream.close();
            }
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            y = PAGE_HEIGHT - MARGIN;
        }

        private void ensureSpace(float needed) throws IOException {
            if (y - needed < MARGIN) {
                newPage();
            }
        }

        void spacer(float pts) throws IOException {
            y -= pts;
            ensureSpace(20);
        }

        void drawRule() throws IOException {
            ensureSpace(12);
            stream.setLineWidth(1.0f);
            stream.moveTo(MARGIN, y);
            stream.lineTo(MARGIN + CONTENT_WIDTH, y);
            stream.stroke();
            y -= 10;
        }

        void drawThinRule() throws IOException {
            ensureSpace(10);
            stream.setLineWidth(0.5f);
            stream.moveTo(MARGIN, y);
            stream.lineTo(MARGIN + CONTENT_WIDTH, y);
            stream.stroke();
            y -= 8;
        }

        void writeSectionHeading(String text) throws IOException {
            ensureSpace(20);
            writeRaw(sanitize(text), fontBold, 11, MARGIN, y);
            y -= 16;
        }

        void writeLine(String text, PDType1Font font, float fontSize, float lineHeight) throws IOException {
            for (String wrapped : wrap(sanitize(text), 95)) {
                ensureSpace(lineHeight);
                writeRaw(wrapped, font, fontSize, MARGIN, y);
                y -= lineHeight;
            }
        }

        void writeKeyValue(String key, String value) throws IOException {
            List<String> lines = wrap(sanitize(value), 68);
            for (int i = 0; i < lines.size(); i++) {
                ensureSpace(13);
                if (i == 0) {
                    writeRaw(sanitize(key) + ":", fontBold, 9, MARGIN, y);
                }
                writeRaw(lines.get(i), fontRegular, 9, MARGIN + 145, y);
                y -= 13;
            }
        }

        void writeSummaryRow(String label, String amount, boolean bold) throws IOException {
            ensureSpace(15);
            PDType1Font font = bold ? fontBold : fontRegular;
            float size = bold ? 10f : 9.5f;
            writeRaw(sanitize(label), font, size, MARGIN, y);
            String cleanAmt = sanitize(amount);
            float amtWidth = font.getStringWidth(cleanAmt) / 1000f * size;
            writeRaw(cleanAmt, font, size, MARGIN + CONTENT_WIDTH - amtWidth, y);
            y -= 15;
        }

        void writeTableHeader() throws IOException {
            ensureSpace(18);
            writeRaw("Course", fontBold, 8.5f, MARGIN, y);
            writeRaw("Txns", fontBold, 8.5f, MARGIN + 195, y);
            writeRaw("Gross", fontBold, 8.5f, MARGIN + 230, y);
            writeRaw("Refunds", fontBold, 8.5f, MARGIN + 290, y);
            writeRaw("Comm.", fontBold, 8.5f, MARGIN + 350, y);
            writeRaw("TDS", fontBold, 8.5f, MARGIN + 410, y);
            writeRaw("Net", fontBold, 8.5f, MARGIN + 462, y);
            y -= 12;
            drawThinRule();
        }

        void writeCourseRow(StatementCourseLineItemDto item) throws IOException {
            ensureSpace(14);
            String title = sanitize(item.getCourseTitle());
            if (title.length() > 34) {
                title = title.substring(0, 31) + "...";
            }
            writeRaw(title, fontRegular, 8.5f, MARGIN, y);
            writeRaw(String.valueOf(item.getTransactionCount()), fontRegular, 8.5f, MARGIN + 195, y);
            writeRaw(formatNum(item.getGrossSales()), fontRegular, 8.5f, MARGIN + 230, y);
            writeRaw(formatNum(item.getRefundsAmount()), fontRegular, 8.5f, MARGIN + 290, y);
            writeRaw(formatNum(item.getTotalCommission()), fontRegular, 8.5f, MARGIN + 350, y);
            writeRaw(formatNum(item.getTdsAmount()), fontRegular, 8.5f, MARGIN + 410, y);
            writeRaw(formatNum(item.getNetPayable()), fontBold, 8.5f, MARGIN + 462, y);
            y -= 14;
        }

        private void writeRaw(String text, PDType1Font font, float fontSize, float xPos, float yPos) throws IOException {
            stream.beginText();
            stream.setFont(font, fontSize);
            stream.newLineAtOffset(xPos, yPos);
            stream.showText(text);
            stream.endText();
        }

        void close() throws IOException {
            if (stream != null) {
                stream.close();
            }
        }
    }

    private static List<String> wrap(String text, int maxChars) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            result.add("");
            return result;
        }
        String remaining = text;
        while (remaining.length() > maxChars) {
            int split = remaining.lastIndexOf(' ', maxChars);
            if (split <= 0) {
                split = maxChars;
            }
            result.add(remaining.substring(0, split).trim());
            remaining = remaining.substring(split).trim();
        }
        if (!remaining.isEmpty()) {
            result.add(remaining);
        }
        return result;
    }

    private static String sanitize(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t') {
                sb.append(' ');
            } else if (c == '•') {
                sb.append('*');
            } else if (c == '₹') {
                sb.append("INR ");
            } else if (c >= 32 && c <= 126) {
                sb.append(c);
            } else {
                sb.append('?');
            }
        }
        return sb.toString();
    }

    private static String formatMoney(String currency, BigDecimal amount) {
        return currency + " " + formatNum(amount);
    }

    private static String formatNum(BigDecimal amount) {
        return (amount == null ? BigDecimal.ZERO : amount).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String formatPct(BigDecimal rate) {
        BigDecimal pct = (rate == null ? BigDecimal.ZERO : rate)
                .multiply(new BigDecimal("100"))
                .setScale(2, RoundingMode.HALF_UP);
        return pct.stripTrailingZeros().toPlainString() + "%";
    }

    private static String formatTs(LocalDateTime dt) {
        return dt == null ? "N/A" : dt.format(TS_FMT);
    }

    private static String formatDate(LocalDateTime dt) {
        return dt == null ? "N/A" : dt.format(DATE_FMT);
    }

    private static String safeStr(String s) {
        return s == null ? "" : s;
    }

    private static int safeInt(Integer i) {
        return i == null ? 0 : i;
    }
}
