package com.olp.controller;

import com.olp.dto.*;
import com.olp.dto.PaymentSimulationDtos.*;
import com.olp.entity.User;
import com.olp.entity.Wallet;
import com.olp.exception.InvalidCredentialsException;
import com.olp.repository.UserRepository;
import com.olp.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentExtendedControllersTest {

    @Mock private BankAccountService bankAccountService;
    @Mock private StripePaymentService stripePaymentService;
    @Mock private UserRepository userRepository;
    @Mock private FinancialDocumentService financialDocumentService;
    @Mock private WalletService walletService;
    @Mock private SimulatedPaymentMethods simulatedMethods;
    @Mock private PaymentEventActions paymentEventActions;
    @Mock private PaymentWebhookService paymentWebhookService;
    @Mock private PaymentWebhookAuthenticator paymentWebhookAuthenticator;
    @Mock private PaymentSubscriptionService subscriptionService;
    @Mock private PaymentAuditService paymentAuditService;
    @Mock private PaymentEvidenceService paymentEvidenceService;
    @Mock private PaymentMaintenanceService paymentMaintenanceService;
    @Mock private OrderExpirationService orderExpirationService;
    @Mock private RoyaltyRefundService royaltyRefundService;
    @Mock private CourseCompletionService courseCompletionService;

    private User adminUser() {
        User u = new User("Admin", "adm@olp.test", "h", "admin", "active");
        u.setId(1);
        return u;
    }

    private User studentUser() {
        User u = new User("Sam", "sam@olp.test", "h", "student", "active");
        u.setId(10);
        return u;
    }

    @Test
    void bankAccountStripeAndDocumentControllers_validateInputsSetHeadersAndDelegate() {
        User admin = adminUser();
        User student = studentUser();

        BankAccountController bankCtrl = new BankAccountController(bankAccountService);
        when(bankAccountService.current(student)).thenReturn(Map.of("status", "verified"));
        assertEquals("verified", bankCtrl.current(student).get("status"));
        assertThrows(IllegalArgumentException.class, () -> bankCtrl.save(student, null));
        when(bankAccountService.save(eq(student), any(BankPayoutRequest.class), eq("Sam"), eq(true)))
                .thenReturn(Map.of("saved", true));
        assertEquals(true, bankCtrl.save(student, new BankAccountRequest("1234", "SBIN0001", "SBI", "Sam", true)).get("saved"));
        when(bankAccountService.pending(admin)).thenReturn(List.of(Map.of("id", 1)));
        assertEquals(1, bankCtrl.pending(admin).size());
        assertThrows(IllegalArgumentException.class, () -> bankCtrl.decide(admin, null));
        when(bankAccountService.decide(admin, 10, "acc-2", true, true, "ok")).thenReturn(Map.of("approved", true));
        assertEquals(true, bankCtrl.decide(admin, new BankAccountDecisionRequest(10, "acc-2", true, true, "ok")).get("approved"));

        StripePaymentController stripeCtrl = new StripePaymentController(stripePaymentService, userRepository);
        assertEquals(401, stripeCtrl.createSession(null, null, Map.of()).getStatusCode().value());
        PaymentTransactionResponse txn = new PaymentTransactionResponse();
        txn.setOrderId("ORD-77");
        txn.setAmount(new BigDecimal("499.00"));
        when(stripePaymentService.createLocalPayment(student, 1, new BigDecimal("499"))).thenReturn(txn);
        ResponseEntity<?> sessionRes = stripeCtrl.createSession(
                null, new UsernamePasswordAuthenticationToken(student, null, List.of()), Map.of("courseId", "abc"));
        assertEquals(200, sessionRes.getStatusCode().value());
        assertEquals("ORD-77", ((Map<?, ?>) sessionRes.getBody()).get("orderId"));
        assertEquals(400, stripeCtrl.verifySession(student, null, Map.of("orderId", " ")).getStatusCode().value());
        assertEquals("/api/payments/confirm/ORD-77",
                ((Map<?, ?>) stripeCtrl.verifySession(student, null, Map.of("orderId", "ORD-77")).getBody()).get("confirmUrl"));

        FinancialDocumentController docCtrl = new FinancialDocumentController(financialDocumentService);
        when(financialDocumentService.payoutStatement(student, "REF-1")).thenReturn("<html>stmt</html>");
        when(financialDocumentService.commissionInvoice(student, "ORD-1")).thenReturn("<html>comm</html>");
        assertTrue(docCtrl.statement(student, "REF-1").getHeaders().getFirst("Content-Disposition").contains("payout-statement.html"));
        assertTrue(docCtrl.commission(student, "ORD-1").getHeaders().getFirst("Content-Disposition").contains("commission-invoice.html"));
    }

    @Test
    void walletSimulationSubscriptionAuditEvidenceMaintenanceAndCertControllers_workEndToEnd() {
        User admin = adminUser();
        User student = studentUser();

        WalletController walletSingle = new WalletController(walletService);
        assertThrows(InvalidCredentialsException.class, () -> walletSingle.getWallet(null));
        assertThrows(InvalidCredentialsException.class, () -> walletSingle.addRewardCredit(null, null));
        assertThrows(IllegalArgumentException.class, () -> walletSingle.topUp(student, null));
        assertThrows(IllegalArgumentException.class,
                () -> walletSingle.topUp(student, new WalletTopUpRequest(new BigDecimal("100"), "r1", "success", "upi", "tok-1")));
        assertThrows(IllegalArgumentException.class,
                () -> walletSingle.topUp(student, new WalletTopUpRequest(new BigDecimal("100"), "r1", "success", "wallet", null)));

        Wallet w = new Wallet();
        w.setBalance(new BigDecimal("250.00"));
        when(walletService.getOrCreateWallet(student)).thenReturn(w);
        when(walletService.getTransactionHistory(student)).thenReturn(List.of());
        assertEquals(new BigDecimal("250.00"), walletSingle.getWallet(student).getBody().get("balance"));
        assertThrows(IllegalArgumentException.class,
                () -> walletSingle.addRewardCredit(student, Map.of("amount", "NaN")));
        when(walletService.getBalance(student)).thenReturn(new BigDecimal("300.00"));
        assertEquals(new BigDecimal("300.00"), walletSingle.addRewardCredit(student, null).getBody().get("currentBalance"));

        WalletController walletWithMethods = new WalletController(walletService, simulatedMethods);
        when(simulatedMethods.list(student)).thenReturn(List.of(Map.of("token", "tok-1", "method", "upi")));
        when(walletService.topUp(student, new BigDecimal("500"), "req-1", "success")).thenReturn(Map.of("ok", true));
        assertEquals(true, walletWithMethods.topUp(student, new WalletTopUpRequest(new BigDecimal("500"), "req-1", "success", null, "tok-1")).get("ok"));

        PaymentSimulationController simCtrl = new PaymentSimulationController(
                simulatedMethods, paymentEventActions, paymentWebhookService, paymentWebhookAuthenticator);
        assertEquals("revoked", simCtrl.revoke(student, "tok-1").get("status"));
        assertThrows(IllegalArgumentException.class, () -> simCtrl.pay(student, "tok-1", null));
        when(paymentWebhookAuthenticator.sign("payload")).thenReturn("sig");
        when(paymentWebhookService.processWebhook("payload", "sig")).thenReturn(false).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> simCtrl.event("payload"));
        assertEquals(true, simCtrl.event("payload").get("accepted"));

        PaymentSubscriptionController subCtrl = new PaymentSubscriptionController(subscriptionService);
        assertThrows(IllegalArgumentException.class, () -> subCtrl.create(student, null));
        assertThrows(IllegalArgumentException.class, () -> subCtrl.approve(student, "sub-1", null));
        assertEquals("cancelled", subCtrl.cancel(student, "sub-1").get("status"));

        PaymentAuditController auditCtrl = new PaymentAuditController(paymentAuditService);
        assertThrows(AccessDeniedException.class, () -> auditCtrl.history(student));
        Map<String, Object> auditRow = new HashMap<>(Map.of("recordedAt", "2026-11-01T10:00", "providerAccountToken", "secret"));
        when(paymentAuditService.list("payout.hold")).thenReturn(List.of(auditRow));
        List<Map<String, Object>> history = auditCtrl.history(admin);
        assertEquals(1, history.size());
        assertFalse(history.get(0).containsKey("providerAccountToken"));

        PaymentEvidenceController evCtrl = new PaymentEvidenceController(paymentEvidenceService);
        assertThrows(IllegalArgumentException.class, () -> evCtrl.accept(student, "ORD-1", null));
        assertEquals(true, evCtrl.accept(student, "ORD-1", new PolicyAcceptanceRequest("v1")).get("accepted"));
        when(paymentEvidenceService.evidence(admin, "ORD-1")).thenReturn(Map.of("orderId", "ORD-1"));
        assertEquals("ORD-1", evCtrl.evidence(admin, "ORD-1").get("orderId"));

        PaymentMaintenanceController maintCtrl = new PaymentMaintenanceController(
                paymentMaintenanceService, subscriptionService, orderExpirationService, royaltyRefundService);
        assertThrows(AccessDeniedException.class, () -> maintCtrl.run(student));
        when(orderExpirationService.expireStaleOrders()).thenReturn(3);
        when(royaltyRefundService.repairProcessedRefunds()).thenReturn(2);
        Map<String, Object> maintRes = maintCtrl.run(admin);
        assertEquals(3, maintRes.get("expiredOrders"));
        assertEquals(2, maintRes.get("royaltyAdjustments"));

        CertificateController certCtrl = new CertificateController(courseCompletionService);
        CertificateResponse cert = new CertificateResponse();
        cert.setCertificateCode("OLP-1-10-ABC");
        when(courseCompletionService.verifyCertificate("OLP-1-10-ABC")).thenReturn(cert);
        assertEquals("OLP-1-10-ABC", certCtrl.verifyCertificatePath("OLP-1-10-ABC").getBody().getCertificateCode());
        assertEquals("OLP-1-10-ABC", certCtrl.getCertificateByCode("OLP-1-10-ABC").getBody().getCertificateCode());
        assertEquals("OLP-1-10-ABC", certCtrl.verifyCertificateQuery("OLP-1-10-ABC").getBody().getCertificateCode());
    }
}
