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
class PaymentSimulationReviewTest {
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

    @Test void repeatedFailureMustRestoreWalletOnlyOnce() {
        var o = order("200.00");
        payments.failPayment(o.getOrderId());
        payments.failPayment(o.getOrderId());
        amount("200.00", wallets.getBalance(student), "Repeated failure minted wallet credit");
    }
    @Test void expiredOrderMustRemainUnconfirmableOnRetry() {
        var o = order("200.00"); expire(o.getOrderId());
        assertThrows(IllegalStateException.class, () -> payments.confirmPayment(o.getOrderId()));
        amount("200.00", wallets.getBalance(student), "Expiry should return held wallet funds");
        assertThrows(IllegalStateException.class, () -> payments.confirmPayment(o.getOrderId()),
                "Second confirmation must not enroll after wallet funds were returned");
    }
    @Test void failedOrderMustNotSettleAfterWalletWasReturned() {
        var o = order("200.00"); payments.failPayment(o.getOrderId());
        assertThrows(IllegalStateException.class, () -> payments.confirmPayment(o.getOrderId()));
    }
    @Test void partialWalletMustPreserveTotalSaleForRevenueSplit() {
        var o = order("200.00"); payments.confirmPayment(o.getOrderId());
        var e = earnings.findAll().get(0);
        amount("400.00", e.getNetInstructorEarning(), "500 sale requires 80 percent instructor share");
        amount("100.00", e.getPlatformCommission(), "500 sale requires 20 percent commission");
    }
    @Test void fullWalletMustPreserveTotalSaleForRevenueSplit() {
        var o = order("500.00");
        assertEquals("success", o.getStatus());
        amount("400.00", earnings.findAll().get(0).getNetInstructorEarning(), "Wallet-only course must retain its sale value");
    }
    @Test void fullRefundMustRestoreWalletPortion() {
        var o = order("200.00"); payments.confirmPayment(o.getOrderId());
        refunds.processRefund(student, new RefundRequest(o.getOrderId(), null, "Full cancellation"));
        amount("200.00", wallets.getBalance(student), "Full cancellation must also return wallet portion");
    }
    @Test void anonymousRefundMustBeDenied() {
        var o = order("0.00"); payments.confirmPayment(o.getOrderId());
        assertThrows(AccessDeniedException.class,
                () -> refunds.processRefund(null, new RefundRequest(o.getOrderId(), null, "Anonymous cancellation")));
    }
    @Test void unknownInvoiceReferenceMustNotReturnAnotherInvoice() {
        var o = order("0.00"); payments.confirmPayment(o.getOrderId());
        assertThrows(ResourceNotFoundException.class, () -> invoices.getInvoiceData(student, "NO-SUCH-INVOICE"));
    }
    @Test void anonymousAdminHistoryIsDenied() {
        assertThrows(AccessDeniedException.class, () -> payments.getAllTransactions(null));
        assertThrows(AccessDeniedException.class, () -> refunds.getAllRefunds(null));
    }
    @Test void invoiceAccessDeniesAnonymousAndUnrelatedStudent() {
        var o = order("0.00"); payments.confirmPayment(o.getOrderId());
        User stranger = users.save(new User("Stranger", "stranger@student.invalid", "hash", "student", "active"));
        assertThrows(AccessDeniedException.class, () -> invoices.getInvoiceData(null, o.getOrderId()));
        assertThrows(AccessDeniedException.class, () -> invoices.getInvoiceData(stranger, o.getOrderId()));
    }
    @Test void webhookCaptureCreatesInstructorEarning() {
        var o = order("0.00");
        assertTrue(securedWebhook("{\"event\":\"payment.confirmed\",\"event_id\":\"review-capture\",\"order_id\":\"" + o.getOrderId() + "\"}", "demo"));
        assertEquals(1, earnings.count());
        amount("400.00", earnings.findAll().get(0).getNetInstructorEarning(), "Cash simulation royalty");
    }
}
