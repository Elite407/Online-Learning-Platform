package com.olp.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class PaymentWebhookSignatureTest {

    private static final String VALID_SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void constructor_validatesSharedRequirementAndSecretLength() {
        assertThrows(IllegalArgumentException.class, () -> new PaymentWebhookSignature("", true));
        assertThrows(IllegalArgumentException.class, () -> new PaymentWebhookSignature("   ", true));
        assertThrows(IllegalArgumentException.class, () -> new PaymentWebhookSignature(null, true));
        assertThrows(IllegalArgumentException.class, () -> new PaymentWebhookSignature("too-short-secret", false));

        assertEquals(32, VALID_SECRET.getBytes(StandardCharsets.UTF_8).length);
        PaymentWebhookSignature sig = new PaymentWebhookSignature(VALID_SECRET, true);
        String payload = "{\"event\":\"payment.confirmed\"}";
        String header = sig.sign(payload);
        assertTrue(sig.verify(payload, header));
    }

    @Test
    void verify_enforcesSizeWindowFormatAndTamperChecks() {
        PaymentWebhookSignature sig = new PaymentWebhookSignature(VALID_SECRET);
        assertFalse(sig.verify(null, sig.sign("a")));
        assertFalse(sig.verify("   ", sig.sign("a")));
        assertFalse(sig.verify("a".repeat(16385), sig.sign("a".repeat(16385))));
        assertTrue(sig.verify("a".repeat(16384), sig.sign("a".repeat(16384))));

        assertFalse(sig.verify("{}", null));
        assertFalse(sig.verify("{}", "t=123,v1=short"));
        assertFalse(sig.verify("{}", "t=1,v1=" + "0".repeat(64)));
        assertFalse(sig.verify("{}", sig.sign("{\"other\":1}")));
    }
}
