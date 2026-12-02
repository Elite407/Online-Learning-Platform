package com.olp.service;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PaymentWebhookServiceTest {
    private final PaymentWebhookSignature h=new PaymentWebhookSignature("test-only-signing-secret-over-32-bytes");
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
}
