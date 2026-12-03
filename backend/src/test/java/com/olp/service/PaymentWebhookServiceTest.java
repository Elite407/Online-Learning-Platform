package com.olp.service;

import com.olp.entity.*;
import com.olp.repository.PaymentRepository;
import com.olp.repository.WebhookEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentWebhookServiceTest {
    private final PaymentWebhookSignature h=new PaymentWebhookSignature("test-only-signing-secret-over-32-bytes");
    @Mock private PaymentRepository payments;
    @Mock private WebhookEventRepository events;
    @Mock private PaymentService settlement;
    @Mock private PaymentEventActions actions;
    @Mock private PaymentWebhookAuthenticator signatures;
    @Mock private InstructorPayoutHistoryService payoutHistoryService;

    private PaymentWebhookService service;
    private Payment payment;

    @BeforeEach
    void setUp() {
        service = new PaymentWebhookService(payments, events, settlement, actions, signatures);
        ReflectionTestUtils.setField(service, "payoutHistoryService", payoutHistoryService);
        payment = new Payment();
        payment.setId(55);
        payment.setOrderId("OLP-123");
    }

    @Test void correctSignatureAndUnmodifiedBytesAreRequired() {
        String p="{\"event\":\"payment.confirmed\"}";
        String sig=h.sign(p);
        assertTrue(h.verify(p,sig));
        assertFalse(h.verify(p+" ",sig));
        assertFalse(h.verify(p,null));
        assertFalse(h.verify(p,"forged"));
        assertFalse(h.verify(p,sig.replaceFirst("t=[0-9]+","t=1")));
        assertFalse(h.verify("",sig));
    }
    @Test void secretIsNotSharedAcrossInstancesUnlessConfigured() {
        PaymentWebhookSignature other=new PaymentWebhookSignature("");
        assertFalse(other.verify("{}",h.sign("{}")));
    }

    @Test
    void processWebhook_rejectsInvalidSignatureJsonUnknownFieldsAndInvalidIds() {
        when(signatures.verify(anyString(), any())).thenReturn(false);
        assertFalse(service.processWebhook("{}", "sig"));

        when(signatures.verify(anyString(), any())).thenReturn(true);
        assertFalse(service.processWebhook("not-json", "sig"));
        assertFalse(service.processWebhook("[1,2]", "sig"));
        assertFalse(service.processWebhook("{\"event\":\"payment.confirmed\",\"unknown\":\"x\"}", "sig"));
        assertFalse(service.processWebhook("{\"event\":\"unknown.ev\",\"event_id\":\"evt_1\",\"order_id\":\"OLP-123\"}", "sig"));
        assertFalse(service.processWebhook("{\"event\":\"payment.confirmed\",\"event_id\":\"bad id!\",\"order_id\":\"OLP-123\"}", "sig"));
        assertFalse(service.processWebhook("{\"event\":\"payment.confirmed\",\"event_id\":\"evt_1\",\"order_id\":\"BAD-1\"}", "sig"));
        verifyNoInteractions(events);
    }

    @Test
    void processWebhook_handlesReplayPaymentConfirmedLateCaptureFailedPendingAndRefunds() {
        when(signatures.verify(anyString(), any())).thenReturn(true);
        when(payments.findByOrderIdForUpdate("OLP-123")).thenReturn(Optional.of(payment));

        // Idempotent replay vs tampered payload replay
        String confirmedCreated = "{\"event\":\"payment.confirmed\",\"event_id\":\"evt_dup\",\"order_id\":\"OLP-123\"}";
        when(events.findByEventId("evt_dup")).thenReturn(Optional.of(new WebhookEvent("evt_dup", "payment.confirmed", confirmedCreated)));
        assertTrue(service.processWebhook(confirmedCreated, "sig"));
        assertFalse(service.processWebhook(confirmedCreated.replace("evt_dup", "evt_dup") + " ", "sig"));

        // payment.confirmed when created -> confirmPayment
        when(events.findByEventId(anyString())).thenReturn(Optional.empty());
        when(settlement.getOrderStatus("OLP-123")).thenReturn(Map.of("status", "created"));
        assertTrue(service.processWebhook("{\"event\":\"payment.confirmed\",\"event_id\":\"e1\",\"order_id\":\"OLP-123\"}", "sig"));
        verify(settlement).confirmPayment("OLP-123");
        verify(events).save(argThat(e -> "e1".equals(e.getEventId())));

        // payment.confirmed when expired -> reverseLateCapture
        when(settlement.getOrderStatus("OLP-123")).thenReturn(Map.of("status", "expired"));
        assertTrue(service.processWebhook("{\"event\":\"payment.confirmed\",\"event_id\":\"e2\",\"order_id\":\"OLP-123\"}", "sig"));
        verify(actions).reverseLateCapture(payment);

        // payment.failed & payment.pending
        assertTrue(service.processWebhook("{\"event\":\"payment.failed\",\"event_id\":\"e3\",\"order_id\":\"OLP-123\"}", "sig"));
        verify(settlement).failPayment("OLP-123");
        assertTrue(service.processWebhook("{\"event\":\"payment.pending\",\"event_id\":\"e4\",\"order_id\":\"OLP-123\"}", "sig"));

        // refund.processed & missing refund_id
        assertThrows(IllegalArgumentException.class,
                () -> service.processWebhook("{\"event\":\"refund.processed\",\"event_id\":\"e5\",\"order_id\":\"OLP-123\"}", "sig"));
        assertTrue(service.processWebhook("{\"event\":\"refund.processed\",\"event_id\":\"e6\",\"order_id\":\"OLP-123\",\"refund_id\":\"rfd_1\"}", "sig"));
        verify(actions).refund(payment, "rfd_1", "processed");
    }

    @Test
    void processWebhook_handlesPayoutEventsByOrderOrGatewayRefAndChargebacks() {
        when(signatures.verify(anyString(), any())).thenReturn(true);
        when(events.findByEventId(anyString())).thenReturn(Optional.empty());

        // Payout by payout_reference without order_id
        String byRef = "{\"event\":\"payout.successful\",\"event_id\":\"e_ref1\",\"payout_reference\":\"UTR_99.1\",\"reason\":\"done\"}";
        assertTrue(service.processWebhook(byRef, "sig"));
        verify(payoutHistoryService).applyPayoutWebhookByReference("UTR_99.1", "payout.successful", "e_ref1", "done");
        verify(events).save(argThat(e -> "e_ref1".equals(e.getEventId())));

        // Invalid gateway reference returns false
        assertFalse(service.processWebhook("{\"event\":\"payout.failed\",\"event_id\":\"e_badref\",\"gateway_reference\":\"bad ref!\"}", "sig"));

        // Replay on gateway-ref webhook
        when(events.findByEventId("e_ref1")).thenReturn(Optional.of(new WebhookEvent("e_ref1", "payout.successful", byRef)));
        assertTrue(service.processWebhook(byRef, "sig"));
        verify(payoutHistoryService, times(1)).applyPayoutWebhookByReference(any(), any(), any(), any());

        // Null payoutHistoryService when order omitted throws IllegalStateException
        ReflectionTestUtils.setField(service, "payoutHistoryService", null);
        assertThrows(IllegalStateException.class,
                () -> service.processWebhook("{\"event\":\"payout.delayed\",\"event_id\":\"e_noref\",\"gateway_reference\":\"UTR_1\"}", "sig"));

        // Payout with order_id: pending -> processing, successful -> paid, failed -> failed
        ReflectionTestUtils.setField(service, "payoutHistoryService", payoutHistoryService);
        when(payments.findByOrderIdForUpdate("OLP-123")).thenReturn(Optional.of(payment));
        when(events.findByEventId("e_p1")).thenReturn(Optional.empty());
        when(events.findByEventId("e_p2")).thenReturn(Optional.empty());
        when(events.findByEventId("e_cb1")).thenReturn(Optional.empty());
        when(events.findByEventId("e_cb2")).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class,
                () -> service.processWebhook("{\"event\":\"payout.pending\",\"event_id\":\"e_p0\",\"order_id\":\"OLP-123\"}", "sig"));
        assertTrue(service.processWebhook("{\"event\":\"payout.pending\",\"event_id\":\"e_p1\",\"order_id\":\"OLP-123\",\"earning_id\":9,\"gateway_reference\":\"GW-9\"}", "sig"));
        verify(actions).payout(payment, 9, "processing");
        verify(payoutHistoryService).syncPayoutWebhookForEarning(payment, 9, "GW-9", "payout.pending", "e_p1", "");

        assertTrue(service.processWebhook("{\"event\":\"payout.successful\",\"event_id\":\"e_p2\",\"order_id\":\"OLP-123\",\"earning_id\":9}", "sig"));
        verify(actions).payout(payment, 9, "paid");

        // Chargebacks
        assertTrue(service.processWebhook("{\"event\":\"chargeback.opened\",\"event_id\":\"e_cb1\",\"order_id\":\"OLP-123\",\"reason\":\"fraud\"}", "sig"));
        verify(actions).dispute(payment, "chargeback.opened", "");
        verify(payoutHistoryService).applyDisputeState(payment, true, "", "e_cb1", "fraud");

        assertTrue(service.processWebhook("{\"event\":\"chargeback.resolved\",\"event_id\":\"e_cb2\",\"order_id\":\"OLP-123\",\"outcome\":\"won\"}", "sig"));
        verify(actions).dispute(payment, "chargeback.resolved", "won");
        verify(payoutHistoryService).applyDisputeState(payment, false, "won", "e_cb2", "");
    }
}
