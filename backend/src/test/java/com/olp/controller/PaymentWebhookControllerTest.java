package com.olp.controller;

import com.olp.service.PaymentWebhookService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for PaymentWebhookController (FR-PG14, FR-PG15).
 */
@ExtendWith(MockitoExtension.class)
class PaymentWebhookControllerTest {

    @Mock
    private PaymentWebhookService webhookService;

    @InjectMocks
    private PaymentWebhookController webhookController;

    @Test
    @DisplayName("POST /api/payments/webhook returns 200 when signature and payload are valid")
    void testHandleWebhook_Success() {
        String payload = "{\"event\":\"payment.captured\"}";
        String sig = "valid_signature_123";

        when(webhookService.processWebhook(payload, sig)).thenReturn(true);

        ResponseEntity<Map<String, Object>> response = webhookController.handleWebhook(payload, sig);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("success", response.getBody().get("status"));
        assertEquals("Webhook event processed", response.getBody().get("message"));
    }

    @Test
    @DisplayName("POST /api/payments/webhook returns 400 when signature or payload is invalid")
    void testHandleWebhook_InvalidSignature_ReturnsBadRequest() {
        String payload = "{\"event\":\"payment.captured\"}";
        String sig = "invalid_sig";

        when(webhookService.processWebhook(payload, sig)).thenReturn(false);

        ResponseEntity<Map<String, Object>> response = webhookController.handleWebhook(payload, sig);

        assertNotNull(response);
        assertEquals(400, response.getStatusCode().value());
        assertEquals("error", response.getBody().get("status"));
        assertEquals("Invalid webhook signature or payload", response.getBody().get("message"));
    }
}
