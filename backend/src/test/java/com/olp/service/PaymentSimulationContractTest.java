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
class PaymentSimulationContractTest {
    @Autowired PaymentWebhookSignature signatures;
    @Autowired SimulatedPaymentMethods methods;
    @Autowired PaymentEventActions actions;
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

    String payload(String type,String id,String order,String extra) {
        return "{\"event\":\""+type+"\",\"event_id\":\""+id+"\",\"order_id\":\""+order+"\""+extra+"}";
    }
    void event(String type,String id,String order,String extra) {
        String p=payload(type,id,order,extra); assertTrue(webhooks.processWebhook(p,signatures.sign(p)));
    }
    @Test void forgedEventCannotWriteAnyRecords() {
        var o=order("200.00"); String p=payload("payment.confirmed","bad",o.getOrderId(),"");
        assertFalse(webhooks.processWebhook(p,"forged"));
        assertFalse(webhooks.processWebhook(p,null));
        assertEquals(0,events.count()); assertEquals(0,enrollments.count());
        assertEquals("created",paymentRows.findByOrderId(o.getOrderId()).orElseThrow().getStatus());
    }
    @Test void callbackUsesTimeoutEvenBeforeAnyPolling() {
        var o=order("200.00");expire(o.getOrderId());
        event("payment.confirmed","late",o.getOrderId(),"");
        assertEquals("expired",paymentRows.findByOrderId(o.getOrderId()).orElseThrow().getStatus());
        amount("200",wallets.getBalance(student),"Wallet released");assertEquals(0,enrollments.count());
    }
    @Test void duplicateAndConflictingEventIdsAreHandledSafely() {
        var o=order("0"); event("payment.confirmed","same",o.getOrderId(),"");
        event("payment.confirmed","same",o.getOrderId(),"");
        String changed=payload("payment.failed","same",o.getOrderId(),"");
        assertFalse(webhooks.processWebhook(changed,signatures.sign(changed)));
        assertTrue(events.existsByEventId("same"));assertEquals(1,earnings.count());assertEquals(1,enrollments.count());
    }
    @Test void pendingRefundHasNoEffectUntilProcessedAndCreditsOnlyOnce() {
        var o=order("200");payments.confirmPayment(o.getOrderId());
        var r=actions.requestRefund(student,new RefundRequest(o.getOrderId(),null,"Cancel"));
        String extra=",\"refund_id\":\""+r.get("refundId")+"\"";
        event("refund.pending","pending",o.getOrderId(),extra); amount("0",wallets.getBalance(student),"Pending funds held");
        assertEquals(1,enrollments.count());
        event("refund.processed","complete",o.getOrderId(),extra);
        event("refund.processed","repeat",o.getOrderId(),extra);
        event("refund.failed","late_failure",o.getOrderId(),extra);
        amount("200",wallets.getBalance(student),"One wallet restoration");assertEquals(0,enrollments.count());
        assertEquals("processed",refundRows.findAll().get(0).getStatus());
    }
    @Test void failedRefundPreservesPurchaseAndWallet() {
        var o=order("200");payments.confirmPayment(o.getOrderId());
        var r=actions.requestRefund(student,new RefundRequest(o.getOrderId(),null,"Cancel"));
        event("refund.failed","failed",o.getOrderId(),",\"refund_id\":\""+r.get("refundId")+"\"");
        assertEquals(1,enrollments.count());amount("0",wallets.getBalance(student),"Failed refund cannot credit");
        assertEquals("failed",refundRows.findAll().get(0).getStatus());
    }
    @Test void payoutUpdatesAndChargebackHoldAreAppliedToCorrectSale() {
        var o=order("0");payments.confirmPayment(o.getOrderId());int id=earnings.findAll().get(0).getId();
        String extra=",\"earning_id\":"+id;
        event("payout.processing","p1",o.getOrderId(),extra);
        event("payout.delayed","p2",o.getOrderId(),extra);assertEquals("delayed",earnings.findById(id).orElseThrow().getPayoutStatus());
        event("payout.failed","p3",o.getOrderId(),extra);assertEquals("failed",earnings.findById(id).orElseThrow().getPayoutStatus());
        event("chargeback.opened","d1",o.getOrderId(),"");
        assertThrows(IllegalStateException.class,()->event("payout.successful","blocked",o.getOrderId(),extra));
        assertFalse(events.existsByEventId("blocked"));
        event("chargeback.resolved","d2",o.getOrderId(),",\"outcome\":\"won\"");
        event("payout.successful","p4",o.getOrderId(),extra);
        event("payout.failed","p5",o.getOrderId(),extra);assertEquals("paid",earnings.findById(id).orElseThrow().getPayoutStatus());
    }
    @Test void lostDisputeRevokesEnrollmentAndRetainsAudit() {
        var o=order("0");payments.confirmPayment(o.getOrderId());
        event("chargeback.opened","d1",o.getOrderId(),"");
        event("chargeback.resolved","d2",o.getOrderId(),",\"outcome\":\"lost\"");
        assertEquals(0,enrollments.count());assertEquals("reversed",earnings.findAll().get(0).getPayoutStatus());
        assertTrue(events.existsByEventId("d1"));
        assertTrue(events.existsByEventId("d2"));
    }
    @Test void tokenRequiresConsentAndOwnerAndCanBeReusedThenRevoked() {
        assertThrows(IllegalArgumentException.class,()->methods.create(student,"card",false));
        String token=(String)methods.create(student,"card",true).get("token");
        assertEquals(1,methods.list(student).size());
        User stranger=users.save(new User("Other","other@test.invalid","hash","student","active"));
        var o=order("0");assertThrows(AccessDeniedException.class,()->methods.pay(stranger,token,o.getOrderId()));
        assertEquals("success",methods.pay(student,token,o.getOrderId()).getStatus());
        assertEquals("success",methods.pay(student,token,o.getOrderId()).getStatus());assertEquals(1,earnings.count());
        var renewal=order("0");methods.pay(student,token,renewal.getOrderId());assertEquals(2,earnings.count());
        methods.revoke(student,token);assertTrue(methods.list(student).isEmpty());
        var next=order("0");assertThrows(IllegalArgumentException.class,()->methods.pay(student,token,next.getOrderId()));
        assertFalse(events.findByEventId(token).orElseThrow().getPayload().contains("cardNumber"));
    }
    @Test void parallelFailureCallbacksRestoreWalletOnlyOnce() throws Exception {
        var o=order("200");
        var pool=java.util.concurrent.Executors.newFixedThreadPool(4);
        try {
            java.util.List<java.util.concurrent.Callable<Boolean>> calls=new java.util.ArrayList<>();
            for(int i=0;i<8;i++){ final int id=i;calls.add(()->{event("payment.failed","race_"+id,o.getOrderId(),"");return true;}); }
            for(var f:pool.invokeAll(calls)) assertTrue(f.get(10,java.util.concurrent.TimeUnit.SECONDS));
        }finally{pool.shutdownNow();}
        amount("200",wallets.getBalance(student),"No double wallet release");
    }
    @Test void concurrentCheckoutCannotSpendWalletTwice() throws Exception {
        wallets.creditWallet(student,new BigDecimal("200"),"Fixture");
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var tasks=java.util.List.<java.util.concurrent.Callable<PaymentOrderResponse>>of(()->order("0"),()->order("0"));
            BigDecimal reserved=BigDecimal.ZERO;
            for(var f:pool.invokeAll(tasks)) reserved=reserved.add(f.get(10,java.util.concurrent.TimeUnit.SECONDS).getWalletAmountUsed());
            amount("200",reserved,"Total reserved across concurrent orders");amount("0",wallets.getBalance(student),"No overspending");
        }finally{pool.shutdownNow();}
    }
}
