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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;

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

    @InjectMocks
    private ReconciliationService reconciliationService;

    private User admin;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        admin = new User("Platform Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);

        student = new User("Alice", "alice@student.com", "hash", "student", "active");
        student.setId(101);

        User instructor = new User("Dr. Sarah", "sarah@instructor.com", "hash", "instructor", "active");
        instructor.setId(201);

        course = new Course(instructor, "Docker & Kubernetes Architecture", "Cloud course", CourseStatus.PUBLISHED);
        course.setId(1);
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
