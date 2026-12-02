package com.olp.service;

import com.olp.dto.ReconciliationReportResponse;
import com.olp.entity.Course;
import com.olp.entity.CourseStatus;
import com.olp.entity.Payment;
import com.olp.entity.Refund;
import com.olp.entity.User;
import com.olp.repository.InstructorEarningRepository;
import com.olp.repository.PaymentRepository;
import com.olp.repository.RefundRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for ReconciliationService based on User Stories:
 * - US-PG12 & FR-A23: Financial ledger audit and payment gateway reconciliation report
 * - Calculation of gross volume, 80/20 royalty liability, discounts, and discrepancy flags
 */
@ExtendWith(MockitoExtension.class)
class ReconciliationServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private RefundRepository refundRepository;
    @Mock private InstructorEarningRepository earningRepository;
    @Mock private PaymentAuditService audit;
    @Mock private PaymentGateway gateway;

    private ReconciliationService service;
    private ReconciliationService reconciliationService;
    private User admin;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new ReconciliationService(paymentRepository, refundRepository, earningRepository);
        ReflectionTestUtils.setField(service, "audit", audit);
        ReflectionTestUtils.setField(service, "gateway", gateway);
        reconciliationService = new ReconciliationService(paymentRepository, refundRepository, earningRepository);

        admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(1);
        student = new User("Sam", "sam@olp.test", "hash", "student");
        student.setId(2);
        course = new Course(admin, "Systems", "Desc", CourseStatus.PUBLISHED);
        course.setId(10);
    }

    private Payment payment(String orderId, String payId, String status, String refundStatus,
                            String amount, String fee, String earning, String discount, String wallet, Integer risk) {
        Payment p = new Payment(orderId, student, course, new BigDecimal(amount), "INR");
        p.setPaymentId(payId);
        p.setStatus(status);
        p.setRefundStatus(refundStatus);
        p.setPlatformFee(fee != null ? new BigDecimal(fee) : null);
        p.setInstructorEarning(earning != null ? new BigDecimal(earning) : null);
        p.setDiscountAmount(discount != null ? new BigDecimal(discount) : null);
        p.setWalletAmountUsed(wallet != null ? new BigDecimal(wallet) : null);
        p.setRiskScore(risk);
        return p;
    }

    @Test
    void generateReconciliationReport_rejectsNonAdminAndProducesBalancedReportWhenRecordsMatch() {
        assertThrows(AccessDeniedException.class, () -> service.generateReconciliationReport(null));
        assertThrows(AccessDeniedException.class, () -> service.generateReconciliationReport(student));

        Payment ok = payment("ORD-1", "pay_1", "success", "none", "800.00", "160.00", "640.00", "50.00", "200.00", 59);
        Payment failed = payment("ORD-2", null, "failed", "none", "500.00", null, null, null, null, null);
        Payment refundedPay = payment("ORD-3", "pay_3", "success", "refunded", "500.00", "100.00", "400.00", null, "0.00", null);
        Refund processedRefund = new Refund(refundedPay, "rfnd_3", new BigDecimal("250.00"), "processed", "requested");
        Refund pendingRefund = new Refund(refundedPay, "rfnd_pending", new BigDecimal("50.00"), "pending", "wait");

        when(paymentRepository.findAll()).thenReturn(List.of(ok, failed, refundedPay));
        when(refundRepository.findAll()).thenReturn(List.of(processedRefund, pendingRefund));
        when(audit.list("order.settlement")).thenReturn(List.of(
                Map.of("orderId", "ORD-1", "providerCurrency", "INR", "providerAmount", "800.00")
        ));
        when(audit.list("gateway.reversal")).thenReturn(List.of());
        when(gateway.captureReports()).thenReturn(List.of(
                Map.of("orderId", "ORD-1", "amount", "800.00", "currency", "INR", "providerCurrency", "INR", "providerAmount", "800.00"),
                Map.of("orderId", "ORD-3", "amount", "500.00", "currency", "INR")
        ));
        when(gateway.refundReports()).thenReturn(List.of(
                Map.of("refundId", "rfnd_3", "orderId", "ORD-3", "amount", "250.00")
        ));

        ReconciliationReportResponse report = service.generateReconciliationReport(admin);
        assertEquals("BALANCED", report.getStatus());
        assertEquals(0, report.getUnresolvedDiscrepancies());
        assertEquals(3L, report.getTotalOrdersCount());
        assertEquals(2L, report.getSuccessfulOrdersCount());
        assertEquals(1L, report.getFailedOrdersCount());
        assertEquals(1L, report.getRefundedOrdersCount());
        // ok: 800+200=1000, refundedPay: 500+0=500 -> gross 1500
        assertEquals(new BigDecimal("1500.00"), report.getGrossCapturedVolume());
        assertEquals(new BigDecimal("250.00"), report.getTotalRefundedAmount());
        // fee: (160+100) - (250*100/500 = 50) = 210.00
        assertEquals(new BigDecimal("210.00"), report.getNetPlatformRevenue());
        // liability: (640+400) - (250-50 = 200) = 840.00
        assertEquals(new BigDecimal("840.00"), report.getTotalInstructorLiabilities());
        assertEquals(new BigDecimal("50.00"), report.getTotalDiscountsGranted());
        assertEquals(new BigDecimal("200.00"), report.getTotalWalletCreditsUsed());
    }

    @Test
    void generateReconciliationReport_detectsAllDiscrepancyTypesAndWorksViaAuditFallbackWhenGatewayNull() {
        ReflectionTestUtils.setField(service, "gateway", null);

        Payment missingTokenHighRisk = payment("ORD-BAD", "  ", "success", "none", "100.00", null, null, null, null, 60);
        Payment uncappedPay = payment("ORD-MISS", "pay_m", "success", "none", "300.00", "60.00", "240.00", null, null, 10);
        Payment mismatchPay = payment("ORD-MIS", "pay_x", "failed", "none", "400.00", null, null, null, null, null);
        Refund processedMissingGw = new Refund(uncappedPay, "rfnd_miss", new BigDecimal("100.00"), "processed", "dup");
        Refund zeroAmountOrderRefund = new Refund(
                payment("ORD-Z", "pay_z", "failed", "none", "0.00", null, null, null, "0.00", null),
                "rfnd_z", new BigDecimal("50.00"), "processed", "zero");

        when(paymentRepository.findAll()).thenReturn(List.of(missingTokenHighRisk, uncappedPay, mismatchPay));
        when(refundRepository.findAll()).thenReturn(List.of(processedMissingGw, zeroAmountOrderRefund));
        when(audit.list("order.settlement")).thenReturn(List.of(
                Map.of("orderId", "ORD-BAD", "providerCurrency", "USD", "providerAmount", "1.20")
        ));
        when(audit.list("gateway.reversal")).thenReturn(List.of());
        when(audit.list("gateway.capture")).thenReturn(List.of(
                Map.of("orderId", "ORD-BAD", "amount", "100.00", "currency", "INR", "providerCurrency", "INR", "providerAmount", "100.00"),
                Map.of("orderId", "ORD-ORPHAN", "amount", "50.00", "currency", "INR"),
                Map.of("orderId", "ORD-MIS", "amount", "400.00", "currency", "INR")
        ));
        when(audit.list("gateway.refund")).thenReturn(List.of(
                Map.of("refundId", "rfnd_orphan", "orderId", "ORD-99", "amount", "20.00"),
                Map.of("refundId", "rfnd_z", "orderId", "ORD-WRONG", "amount", "50.00")
        ));

        ReconciliationReportResponse report = service.generateReconciliationReport(admin);
        assertEquals("ATTENTION_REQUIRED", report.getStatus());
        assertTrue(report.getUnresolvedDiscrepancies() >= 7);
        List<String> details = report.getDiscrepancyDetails();
        assertTrue(details.stream().anyMatch(d -> d.contains("without gateway payment ID token")));
        assertTrue(details.stream().anyMatch(d -> d.contains("high fraud risk score (60/100)")));
        assertTrue(details.stream().anyMatch(d -> d.contains("Provider-currency capture mismatch: ORD-BAD")));
        assertTrue(details.stream().anyMatch(d -> d.contains("Gateway capture has no internal order: ORD-ORPHAN")));
        assertTrue(details.stream().anyMatch(d -> d.contains("Gateway capture amount/status/currency mismatch: ORD-MIS")));
        assertTrue(details.stream().anyMatch(d -> d.contains("Missing simulated gateway capture: ORD-MISS")));
        assertTrue(details.stream().anyMatch(d -> d.contains("Gateway refund has no processed internal refund: rfnd_orphan")));
        assertTrue(details.stream().anyMatch(d -> d.contains("Gateway refund amount/order mismatch: rfnd_z")));
        assertTrue(details.stream().anyMatch(d -> d.contains("Missing simulated gateway refund: rfnd_miss")));
    }

    @Test
    @DisplayName("US-PG12 & FR-A23: Generates balanced reconciliation report when all transactions match")
    void testGenerateReconciliationReport_BalancedReport_Success() {
        // Payment 1: ₹1000 success (Platform ₹200, Instructor ₹800, Discount ₹50, Wallet ₹50)
        Payment p1 = new Payment("OLP-ORD-1", student, course, new BigDecimal("1000.00"), "INR");
        p1.setStatus("success");
        p1.setPaymentId("pay_12345");
        p1.setPlatformFee(new BigDecimal("200.00"));
        p1.setInstructorEarning(new BigDecimal("800.00"));
        p1.setDiscountAmount(new BigDecimal("50.00"));
        p1.setWalletAmountUsed(new BigDecimal("50.00"));
        p1.setRiskScore(15);

        // Payment 2: ₹500 failed
        Payment p2 = new Payment("OLP-ORD-2", student, course, new BigDecimal("500.00"), "INR");
        p2.setStatus("failed");

        when(paymentRepository.findAll()).thenReturn(List.of(p1, p2));
        when(refundRepository.findAll()).thenReturn(List.of());

        ReconciliationReportResponse report = reconciliationService.generateReconciliationReport(admin);

        assertNotNull(report);
        assertEquals(2, report.getTotalOrdersCount());
        assertEquals(1, report.getSuccessfulOrdersCount());
        assertEquals(1, report.getFailedOrdersCount());
        assertEquals(0, report.getRefundedOrdersCount());
        assertEquals(new BigDecimal("1050.00"), report.getGrossCapturedVolume());
        assertEquals(new BigDecimal("200.00"), report.getNetPlatformRevenue());
        assertEquals(new BigDecimal("800.00"), report.getTotalInstructorLiabilities());
        assertEquals(new BigDecimal("50.00"), report.getTotalDiscountsGranted());
        assertEquals(new BigDecimal("50.00"), report.getTotalWalletCreditsUsed());
        assertEquals(0, report.getUnresolvedDiscrepancies());
        assertEquals("BALANCED", report.getStatus());
    }

    @Test
    @DisplayName("US-PG12 & FR-A23: Flags discrepancies on missing gateway tokens or high fraud risk scores")
    void testGenerateReconciliationReport_FlagsDiscrepancies() {
        // Payment without gateway token
        Payment p1 = new Payment("OLP-NO-TOKEN", student, course, new BigDecimal("500.00"), "INR");
        p1.setStatus("success");
        p1.setPaymentId(null); // Missing token!
        p1.setRiskScore(20);

        // Payment with high risk score (85 >= 60)
        Payment p2 = new Payment("OLP-HIGH-RISK", student, course, new BigDecimal("800.00"), "INR");
        p2.setStatus("success");
        p2.setPaymentId("pay_high_risk");
        p2.setRiskScore(85);

        when(paymentRepository.findAll()).thenReturn(List.of(p1, p2));
        when(refundRepository.findAll()).thenReturn(List.of());

        ReconciliationReportResponse report = reconciliationService.generateReconciliationReport(admin);

        assertNotNull(report);
        assertEquals(2, report.getUnresolvedDiscrepancies());
        assertEquals("ATTENTION_REQUIRED", report.getStatus());
        assertEquals(2, report.getDiscrepancyDetails().size());
        assertTrue(report.getDiscrepancyDetails().get(0).contains("without gateway payment ID token"));
        assertTrue(report.getDiscrepancyDetails().get(1).contains("high fraud risk score"));
    }

    @Test
    @DisplayName("US-PG12 & FR-A23: Non-admin audit attempt throws 403 AccessDeniedException")
    void testGenerateReconciliationReport_NonAdmin_ThrowsAccessDeniedException() {
        assertThrows(AccessDeniedException.class,
                () -> reconciliationService.generateReconciliationReport(student));
        verify(paymentRepository, never()).findAll();
    }
    @Test
    void onlyProcessedRefundsCountAsReturnedFunds() {
        Payment payment = new Payment("E2E-REFUNDS", student, course, new BigDecimal("500"), "INR");
        when(paymentRepository.findAll()).thenReturn(List.of());
        when(refundRepository.findAll()).thenReturn(List.of(
                new Refund(payment, "processed", new BigDecimal("100"), "processed", "test"),
                new Refund(payment, "pending", new BigDecimal("200"), "pending", "test"),
                new Refund(payment, "failed", new BigDecimal("300"), "failed", "test")));
        assertEquals(new BigDecimal("100"),
                reconciliationService.generateReconciliationReport(admin).getTotalRefundedAmount());
    }
}
