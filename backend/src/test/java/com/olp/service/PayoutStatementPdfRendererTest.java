package com.olp.service;

import com.olp.dto.PayoutStatementResponse;
import com.olp.dto.StatementCourseLineItemDto;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PayoutStatementPdfRendererTest {

    private final PayoutStatementPdfRenderer renderer = new PayoutStatementPdfRenderer();

    @Test
    void renderPdf_rendersOriginalMinimalStatementWithNullOptionalFields() throws Exception {
        PayoutStatementResponse stmt = new PayoutStatementResponse();
        stmt.setVersionNumber(1);
        stmt.setStatus("ISSUED");
        stmt.setStatementNumber("STMT-2026-11-I7-V1");
        stmt.setPeriodLabel("2026-11");
        stmt.setPeriodType("MONTHLY");
        stmt.setInstructorName("Dr. Grace Hopper");
        stmt.setInstructorEmail("grace@olp.test");
        stmt.setIssuedByName("System");
        stmt.setCurrency("INR");
        stmt.setGrossSales(BigDecimal.ZERO);
        stmt.setRefundsAmount(BigDecimal.ZERO);
        stmt.setNetSales(BigDecimal.ZERO);
        stmt.setCommissionRate(new BigDecimal("0.20"));
        stmt.setBaseCommission(BigDecimal.ZERO);
        stmt.setCommissionGstRate(new BigDecimal("0.18"));
        stmt.setCommissionGstAmount(BigDecimal.ZERO);
        stmt.setTotalCommission(BigDecimal.ZERO);
        stmt.setGrossRoyalty(BigDecimal.ZERO);
        stmt.setTdsRate(new BigDecimal("0.10"));
        stmt.setTdsAmount(BigDecimal.ZERO);
        stmt.setAdjustmentAmount(BigDecimal.ZERO);
        stmt.setNetPayableAmount(BigDecimal.ZERO);
        stmt.setConfirmedTransactionsCount(0);
        stmt.setPayoutsCount(0);
        stmt.setPaidOutInPeriod(BigDecimal.ZERO);
        stmt.setSha256Digest("abc123");
        stmt.setStatementSeriesKey("I7-20261101_20261130");
        stmt.setCourseLineItems(null);
        stmt.setCorrectionReason("   ");
        stmt.setCommissionRate(null);
        stmt.setGrossSales(null);

        byte[] bytes = renderer.renderPdf(stmt);
        assertNotNull(bytes);
        assertTrue(bytes.length > 200);

        try (PDDocument doc = Loader.loadPDF(bytes)) {
            assertEquals(1, doc.getNumberOfPages());
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("INSTRUCTOR PAYOUT & TDS STATEMENT"));
            assertTrue(text.contains("Version v1 | Status: ISSUED (Original Issue)"));
            assertTrue(text.contains("STMT-2026-11-I7-V1"));
            assertTrue(text.contains("2026-11 (N/A to N/A)"));
            assertTrue(text.contains("N/A by System"));
            assertTrue(text.contains("Not configured"));
            assertTrue(text.contains("0%"));
            assertTrue(text.contains("18%"));
            assertTrue(text.contains("Confirmed Transactions: 0"));
            assertTrue(text.contains("Payouts Settled in Period: 0 (INR 0.00)"));
            assertTrue(text.contains("No confirmed sales transactions recorded"));
            assertTrue(text.contains("NET PAYABLE AMOUNT"));
            assertTrue(text.contains("INR 0.00"));
            assertTrue(text.contains("SHA-256 Digest: abc123"));
            assertTrue(text.contains("Series Key: I7-20261101_20261130"));
            assertFalse(text.contains("Correction Reason:"));
        }
    }

    @Test
    void renderPdf_handlesMultiPageCourseTableCorrectionBannerSanitizationAndWrapping() throws Exception {
        PayoutStatementResponse stmt = new PayoutStatementResponse();
        stmt.setVersionNumber(2);
        stmt.setStatus("ISSUED");
        stmt.setSupersedesStatementId(15);
        stmt.setCorrectionReason("Manual TDS reconciliation adjustment with audit note spanning enough characters to wrap cleanly across lines");
        stmt.setStatementNumber("STMT-2026-11-I7-V2");
        stmt.setPeriodLabel("2026-11");
        stmt.setPeriodType("MONTHLY");
        stmt.setPeriodStart(LocalDateTime.of(2026, 11, 1, 0, 0));
        stmt.setPeriodEnd(LocalDateTime.of(2026, 11, 30, 23, 59));
        stmt.setIssuedAt(LocalDateTime.of(2026, 12, 1, 10, 30));
        stmt.setIssuedByName("Finance Admin");
        stmt.setInstructorName("Ada Lovelace");
        stmt.setInstructorEmail("ada@olp.test");
        stmt.setMaskedPan("AB•••••34F");
        stmt.setMaskedPayoutAccount("BANK •••• 6789 (₹ Fee)");
        stmt.setCurrency("INR");
        stmt.setGrossSales(new BigDecimal("50000.00"));
        stmt.setRefundsAmount(new BigDecimal("1000.00"));
        stmt.setNetSales(new BigDecimal("49000.00"));
        stmt.setCommissionRate(new BigDecimal("0.20"));
        stmt.setBaseCommission(new BigDecimal("8305.08"));
        stmt.setCommissionGstRate(new BigDecimal("0.18"));
        stmt.setCommissionGstAmount(new BigDecimal("1494.92"));
        stmt.setTotalCommission(new BigDecimal("9800.00"));
        stmt.setGrossRoyalty(new BigDecimal("39200.00"));
        stmt.setTdsRate(new BigDecimal("0.10"));
        stmt.setTdsAmount(new BigDecimal("3920.00"));
        stmt.setAdjustmentAmount(new BigDecimal("250.00"));
        stmt.setNetPayableAmount(new BigDecimal("35530.00"));
        stmt.setConfirmedTransactionsCount(60);
        stmt.setPayoutsCount(2);
        stmt.setPaidOutInPeriod(new BigDecimal("20000.00"));
        stmt.setSha256Digest("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef");
        stmt.setStatementSeriesKey("I7-20261101_20261130");

        stmt.setCorrectionReason("UnbrokenToken" + "X".repeat(80) + "\n\t\r•end");
        stmt.setAdjustmentAmount(new BigDecimal("-50.00"));
        List<StatementCourseLineItemDto> items = new ArrayList<>();
        for (int i = 1; i <= 55; i++) {
            String title = (i == 1)
                    ? "ExactlyThirtyFourCharsCourseTitle!" // length == 34 -> no ellipsis
                    : (i == 2
                        ? "ExactlyThirtyFiveCharsCourseTitle!!" // length == 35 -> truncated to 31 + ...
                        : "Course " + i);
            items.add(new StatementCourseLineItemDto(
                    i, title, i,
                    new BigDecimal("1000.00"), new BigDecimal("0.00"), new BigDecimal("1000.00"),
                    new BigDecimal("200.00"), new BigDecimal("800.00"), new BigDecimal("80.00"),
                    new BigDecimal("720.00")
            ));
        }
        stmt.setCourseLineItems(items);

        byte[] bytes = renderer.renderPdf(stmt);
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            assertTrue(doc.getNumberOfPages() >= 2, "Expected overflow rows to spill onto page 2+");
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("Correction superseding statement #15"));
            assertTrue(text.contains("*end"));
            assertTrue(text.contains("AB*****34F"));
            assertTrue(text.contains("BANK **** 6789 (INR  Fee)"));
            assertTrue(text.contains("INR -50.00"));
            assertFalse(text.contains("+INR -50.00"));
            assertTrue(text.contains("2026-11-01 to 2026-11-30"));
            assertTrue(text.contains("2026-12-01 10:30 by Finance Admin"));
            assertTrue(text.contains("ExactlyThirtyFourCharsCourseTitle!"));
            assertTrue(text.contains("ExactlyThirtyFiveCharsCourseTit..."));
            assertTrue(text.contains("1000.00"));
            assertTrue(text.contains("720.00"));
            assertTrue(text.contains("Course 55"));
            assertTrue(text.contains("INR 35530.00"));
        }
    }
}
