package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.repository.*;
import com.olp.exception.ResourceNotFoundException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;

/** Independent review cases in a disposable snapshot; no real gateway expected. */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = PaymentConcurrencyIntegrationTest.TestConfig.class)
class PaymentSimulationEdgeReviewTest {
    @Autowired PaymentWebhookSignature signatures;
    private boolean securedWebhook(String payload,String unused) { return webhooks.processWebhook(payload,signatures.sign(payload)); }
    @Autowired PaymentService payments;
    @Autowired RefundService refunds;
    @Autowired WalletService wallets;
    @Autowired InvoiceService invoices;
    @Autowired PaymentWebhookService webhooks;
    @Autowired UserRepository users;
    @Autowired CourseRepository courses;
    @Autowired PaymentRepository paymentRows;
    @Autowired EnrollmentRepository enrollments;
    @Autowired InstructorEarningRepository earnings;
    @Autowired RefundRepository refundRows;
    @Autowired WalletRepository walletRows;
    @Autowired WalletTransactionRepository walletTransactions;
    @Autowired WebhookEventRepository events;
    @Autowired JdbcTemplate jdbc;
    User student, instructor;
    Course course;

    void clear() {
        refundRows.deleteAll(); earnings.deleteAll(); enrollments.deleteAll();
        paymentRows.deleteAll(); walletTransactions.deleteAll(); walletRows.deleteAll();
        courses.deleteAll(); users.deleteAll(); events.deleteAll();
    }
    @BeforeEach void setup() {
        clear();
        student = users.save(new User("Review Student", "review@student.invalid", "hash", "student", "active"));
        instructor = users.save(new User("Review Instructor", "review@instructor.invalid", "hash", "instructor", "active"));
        course = new Course(instructor, "Review Course", "Simulation review", CourseStatus.PUBLISHED);
        course.setPrice(new BigDecimal("500.00"));
        course = courses.save(course);
    }
    @AfterEach void cleanup() { clear(); }
    PaymentOrderResponse order(String walletAmount) {
        if (new BigDecimal(walletAmount).signum() > 0)
            wallets.creditWallet(student, new BigDecimal(walletAmount), "Controlled review fixture");
        CreatePaymentOrderRequest req = new CreatePaymentOrderRequest(course.getId(), new BigDecimal("500.00"), "INR");
        req.setUseWallet(true);
        return payments.createPaymentOrder(student, req);
    }
    void amount(String expected, BigDecimal actual, String message) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), message + "; actual=" + actual);
    }
    void expire(String id) {
        jdbc.update("UPDATE payments SET created_at = ? WHERE order_id = ?", LocalDateTime.now().minusMinutes(25), id);
    }


    @Test void invoiceTotalMustIncludeWalletFunding() {
        var o = order("200.00"); payments.confirmPayment(o.getOrderId());
        amount("500.00", invoices.getInvoiceData(student, o.getOrderId()).getTotalAmount(),
                "Receipt total must equal complete sale including wallet funds");
    }
    @Test void explicitPartialRefundMustNotExceedRequestedAmount() {
        var o = order("200.00"); payments.confirmPayment(o.getOrderId());
        var refund = refunds.processRefund(student, new RefundRequest(o.getOrderId(), new BigDecimal("300.00"), "Partial refund of 300 only"));
        amount("300.00", refund.getAmount(), "Explicit partial refund must equal requested amount");
    }
    @Test void separateWalletOnlyPurchasesMustBothBeRefundable() {
        var first = order("500.00");
        var r1 = refunds.processRefund(student, new RefundRequest(first.getOrderId(), null, "First full cancellation"));
        var second = order("0.00"); // Reuse the wallet balance restored by the first refund.
        assertEquals("success", second.getStatus());
        var r2 = assertDoesNotThrow(() -> refunds.processRefund(student,
                new RefundRequest(second.getOrderId(), null, "Second full cancellation")),
                "Distinct wallet refunds need unique persisted refund references");
        assertNotEquals(r1.getRefundId(), r2.getRefundId());
        assertEquals(2, refundRows.count());
    }
    @Test void webhookFailureMustReleaseReservedWalletFunds() {
        var o = order("200.00");
        assertTrue(securedWebhook("{\"event\":\"payment.failed\",\"event_id\":\"review-failure\",\"order_id\":\"" + o.getOrderId() + "\"}", "demo"));
        payments.failPayment(o.getOrderId()); // Retry through the normal failure path must not leave funds held.
        amount("200.00", wallets.getBalance(student), "Failure notification must restore reserved wallet funds once");
    }
    @Test void webhookCaptureMustNotReviveExpiredOrder() {
        var o = order("200.00"); expire(o.getOrderId());
        payments.getOrderStatus(o.getOrderId()); // Polling expires the order and restores the wallet.
        amount("200.00", wallets.getBalance(student), "Expired funds must be released");
        assertTrue(securedWebhook("{\"event\":\"payment.confirmed\",\"event_id\":\"review-late-capture\",\"order_id\":\"" + o.getOrderId() + "\"}", "demo"));
        assertEquals("expired", paymentRows.findByOrderId(o.getOrderId()).orElseThrow().getStatus(),
                "Webhook must obey the same terminal-state guard as normal confirmation");
        assertFalse(enrollments.existsByStudentIdAndCourseId(student.getId(), course.getId()));
    }
}
