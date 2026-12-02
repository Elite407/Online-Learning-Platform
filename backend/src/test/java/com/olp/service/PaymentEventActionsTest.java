package com.olp.service;

import com.olp.dto.RefundRequest;
import com.olp.entity.*;
import com.olp.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentEventActionsTest {

    @Mock private PaymentRepository payments;
    @Mock private RefundRepository refunds;
    @Mock private InstructorEarningRepository earnings;
    @Mock private EnrollmentRepository enrollments;
    @Mock private WalletService wallets;
    @Mock private EmailService emailService;
    @Mock private PaymentAuditService audit;
    @Mock private PaymentSettlementService settlement;
    @Mock private PaymentGateway gateway;
    @Mock private RoyaltyRefundService royalties;

    private PaymentEventActions actions;
    private User student;
    private User otherStudent;
    private User admin;
    private Course course;
    private Payment payment;

    @BeforeEach
    void setUp() {
        actions = new PaymentEventActions(payments, refunds, earnings, enrollments, wallets, emailService);
        ReflectionTestUtils.setField(actions, "audit", audit);
        TransactionSynchronizationManager.initSynchronization();

        student = new User("Alice", "alice@olp.com", "pw", "student", "active");
        student.setId(10);
        otherStudent = new User("Bob", "bob@olp.com", "pw", "student", "active");
        otherStudent.setId(20);
        admin = new User("Admin", "admin@olp.com", "pw", "admin", "active");
        admin.setId(1);

        course = new Course(student, "Distributed Systems", "Desc", CourseStatus.PUBLISHED);
        course.setId(50);

        payment = new Payment();
        payment.setId(100);
        payment.setOrderId("ORD-100");
        payment.setStudent(student);
        payment.setCourse(course);
        payment.setAmount(new BigDecimal("400.00"));
        payment.setWalletAmountUsed(new BigDecimal("100.00"));
        payment.setCurrency("INR");
        payment.setStatus("success");
        payment.setRefundStatus("none");
        payment.setCreatedAt(LocalDateTime.now().minusDays(2));
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void requestRefund_validatesOwnershipEligibilityPaisaAndSavesPendingRefund() {
        assertThrows(AccessDeniedException.class,
                () -> actions.requestRefund(null, new RefundRequest("ORD-100", null, "Reason")));

        when(payments.findByOrderIdForUpdate("ORD-100")).thenReturn(Optional.of(payment));
        assertThrows(AccessDeniedException.class,
                () -> actions.requestRefund(otherStudent, new RefundRequest("ORD-100", null, "Reason")));

        // Sub-paisa / zero amount rejected
        assertThrows(IllegalArgumentException.class,
                () -> actions.requestRefund(student, new RefundRequest("ORD-100", new BigDecimal("1.234"), "Bad scale")));
        assertThrows(IllegalArgumentException.class,
                () -> actions.requestRefund(student, new RefundRequest("ORD-100", BigDecimal.ZERO, "Zero")));
        assertThrows(IllegalArgumentException.class,
                () -> actions.requestRefund(student, new RefundRequest("ORD-100", new BigDecimal("500.01"), "Too high")));

        // Boundary 0.01 paisa and full 500.00 allowed
        when(refunds.existsByPaymentId(100)).thenReturn(false);
        Map<String, Object> fullRefund = actions.requestRefund(admin, new RefundRequest("ORD-100", null, "Need refund"));
        assertEquals("pending", fullRefund.get("status"));
        assertEquals(new BigDecimal("500.00"), fullRefund.get("amount"));
        assertEquals("pending", payment.getRefundStatus());
        verify(refunds).save(any(Refund.class));
        verify(payments).save(payment);

        // Failed payment blocked
        payment.setStatus("failed");
        assertThrows(IllegalStateException.class,
                () -> actions.requestRefund(student, new RefundRequest("ORD-100", new BigDecimal("0.01"), "Reason")));
    }

    @Test
    void refund_processedWithRoyaltiesVsFallbackHaltingAndAfterCommitEmail() {
        Refund pending = new Refund(payment, "RFD-1", new BigDecimal("500.00"), "pending", "Duplicate");
        when(refunds.findByRazorpayRefundId("RFD-1")).thenReturn(Optional.of(pending));
        InstructorEarning earning = new InstructorEarning(admin, course, payment,
                new BigDecimal("400.00"), new BigDecimal("80.00"), new BigDecimal("320.00"));
        when(earnings.findByPaymentId(100)).thenReturn(List.of(earning));

        actions.refund(payment, "RFD-1", "processed");

        assertEquals("refunded", payment.getRefundStatus());
        assertEquals(new BigDecimal("500.00"), payment.getRefundAmount());
        assertEquals("Duplicate", payment.getRefundReason());
        assertEquals("halted", earning.getPayoutStatus());
        verify(wallets).creditWallet(eq(student), eq(new BigDecimal("100.00")), contains("RFD-1"));
        verify(enrollments).deleteByStudentIdAndCourseId(10, 50);
        verify(audit).record(eq("gateway-refund-RFD-1"), eq("gateway.refund"), anyMap());
        verify(refunds).save(pending);
        verify(payments).save(payment);

        // Execute afterCommit synchronization & verify email confirmation + resilient swallow on exception
        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();
        }
        verify(emailService).sendRefundConfirmationEmail(
                "alice@olp.com", "Alice", "Distributed Systems", "ORD-100",
                "RFD-1", new BigDecimal("500.00"), "Duplicate");

        doThrow(new RuntimeException("SMTP down")).when(emailService).sendRefundConfirmationEmail(any(), any(), any(), any(), any(), any(), any());
        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            assertDoesNotThrow(sync::afterCommit);
        }

        // Terminal refund ignored cleanly; non-processed state still saves without enrollment delete
        actions.refund(payment, "RFD-1", "failed");
        verify(refunds, times(1)).save(pending);

        // With royalties & settlement collaborators active
        ReflectionTestUtils.setField(actions, "royalties", royalties);
        ReflectionTestUtils.setField(actions, "settlement", settlement);
        Refund pending2 = new Refund(payment, "RFD-2", new BigDecimal("250.00"), "pending", "Partial");
        when(refunds.findByRazorpayRefundId("RFD-2")).thenReturn(Optional.of(pending2));
        when(settlement.refundRecord(eq(payment), eq("RFD-2"), any())).thenReturn(Map.of("refundId", "RFD-2"));

        actions.refund(payment, "RFD-2", "processed");
        verify(royalties).adjust(payment, new BigDecimal("250.00"), "RFD-2");
    }

    @Test
    void reverseLateCapture_payoutAndDisputeLifecycle() {
        // Ignore if status is not expired/failed/cancelled
        payment.setStatus("success");
        actions.reverseLateCapture(payment);
        verify(refunds, never()).save(any());

        // Reverse expired payment with gateway & settlement
        ReflectionTestUtils.setField(actions, "gateway", gateway);
        ReflectionTestUtils.setField(actions, "settlement", settlement);
        payment.setStatus("expired");
        when(refunds.existsByPaymentId(100)).thenReturn(false);
        when(settlement.forOrder(payment)).thenReturn(Map.of("providerCurrency", "USD", "providerAmount", "5.00"));
        when(gateway.reverseLateCapture("ORD-100", new BigDecimal("5.00"), "USD")).thenReturn("GW-REV-1");
        when(settlement.refundRecord(payment, "GW-REV-1", new BigDecimal("400.00"))).thenReturn(Map.of("ok", true));

        actions.reverseLateCapture(payment);
        assertEquals("refunded", payment.getRefundStatus());
        assertEquals(new BigDecimal("400.00"), payment.getRefundAmount());
        assertEquals("Late capture automatically reversed", payment.getRefundReason());
        verify(refunds).save(argThat(r -> "GW-REV-1".equals(r.getRazorpayRefundId())));
        verify(payments).save(payment);
        verify(audit).record(eq("gateway-capture-ORD-100"), eq("gateway.capture"), anyMap());
        verify(audit).record(eq("gateway-refund-GW-REV-1"), eq("gateway.refund"), anyMap());
        verify(audit).record(eq("reversal-ORD-100"), eq("gateway.reversal"), anyMap());

        // Payout branches
        payment.setStatus("success");
        payment.setRefundStatus("none");
        InstructorEarning unpaidEarning = new InstructorEarning(admin, course, payment,
                BigDecimal.TEN, BigDecimal.ONE, new BigDecimal("9"));
        when(earnings.findById(7)).thenReturn(Optional.of(unpaidEarning));
        actions.payout(payment, 7, "paid");
        assertEquals("paid", unpaidEarning.getPayoutStatus());
        verify(earnings).save(unpaidEarning);

        // Already paid payout is a no-op
        actions.payout(payment, 7, "unpaid");
        verify(earnings, times(1)).save(unpaidEarning);

        // Dispute opened on paid -> disputed_paid, then won -> restores paid; then opened on unpaid & lost -> reversed + deletes enrollment
        InstructorEarning unpaid2 = new InstructorEarning(admin, course, payment,
                BigDecimal.TEN, BigDecimal.ONE, new BigDecimal("9"));
        when(earnings.findByPaymentId(100)).thenReturn(List.of(unpaidEarning, unpaid2));

        actions.dispute(payment, "chargeback.opened", null);
        assertEquals("disputed", payment.getStatus());
        assertEquals("disputed_paid", unpaidEarning.getPayoutStatus());
        assertEquals("disputed", unpaid2.getPayoutStatus());

        actions.dispute(payment, "chargeback.closed", "won");
        assertEquals("success", payment.getStatus());
        assertEquals("paid", unpaidEarning.getPayoutStatus());
        assertEquals("unpaid", unpaid2.getPayoutStatus());

        actions.dispute(payment, "chargeback.opened", null);
        actions.dispute(payment, "chargeback.closed", "lost");
        assertEquals("charged_back", payment.getStatus());
        assertEquals("reversed", unpaidEarning.getPayoutStatus());
        verify(enrollments).deleteByStudentIdAndCourseId(10, 50);

        assertThrows(IllegalArgumentException.class, () -> actions.dispute(payment, "chargeback.closed", "tie"));
    }
}
