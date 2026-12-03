package com.olp.service;

import com.olp.exception.MailDeliveryException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BrevoEmailClientTest {

    private RestTemplateBuilder builderReturning(RestTemplate template) {
        RestTemplateBuilder builder = mock(RestTemplateBuilder.class);
        when(builder.setConnectTimeout(Duration.ofSeconds(5))).thenReturn(builder);
        when(builder.setReadTimeout(Duration.ofSeconds(10))).thenReturn(builder);
        when(builder.build()).thenReturn(template);
        return builder;
    }

    @Test
    void isConfigured_checksBothApiKeyAndFromAddress() {
        RestTemplate rt = mock(RestTemplate.class);
        assertFalse(new BrevoEmailClient(builderReturning(rt), "", "a@b.com", "Name").isConfigured());
        assertFalse(new BrevoEmailClient(builderReturning(rt), "key", "  ", "Name").isConfigured());
        assertFalse(new BrevoEmailClient(builderReturning(rt), null, null, null).isConfigured());

        BrevoEmailClient configured = new BrevoEmailClient(builderReturning(rt), " key-1 ", " from@olp.com ", " ");
        assertTrue(configured.isConfigured());
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendHtml_handlesUnconfiguredSuccessBlankNameAndRestErrors() {
        RestTemplate rt = mock(RestTemplate.class);
        BrevoEmailClient unconfigured = new BrevoEmailClient(builderReturning(rt), "", "from@olp.com", "OLP");
        MailDeliveryException unconfEx = assertThrows(MailDeliveryException.class,
                () -> unconfigured.sendHtml("to@olp.com", "Alice", "Sub", "<p>Hi</p>"));
        assertFalse(unconfEx.isSmtpConfigured());
        verifyNoInteractions(rt);

        BrevoEmailClient configured = new BrevoEmailClient(builderReturning(rt), "api-key-123", "from@olp.com", " ");
        when(rt.postForEntity(eq("https://api.brevo.com/v3/smtp/email"), any(HttpEntity.class), eq(String.class)))
                .thenReturn(ResponseEntity.ok("{\"messageId\":\"1\"}"));

        configured.sendHtml("to@olp.com", "  ", "Hello", "<b>Body</b>");
        verify(rt).postForEntity(eq("https://api.brevo.com/v3/smtp/email"), argThat((HttpEntity<Map<String, Object>> req) ->
                "api-key-123".equals(req.getHeaders().getFirst("api-key"))
                        && MediaType.APPLICATION_JSON.equals(req.getHeaders().getContentType())
                        && "Hello".equals(req.getBody().get("subject"))
                        && "<b>Body</b>".equals(req.getBody().get("htmlContent"))
                        && "Focotech".equals(((Map<?, ?>) req.getBody().get("sender")).get("name"))),
                eq(String.class));

        when(rt.postForEntity(anyString(), any(HttpEntity.class), eq(String.class)))
                .thenThrow(new RestClientException("timeout"));
        MailDeliveryException err = assertThrows(MailDeliveryException.class,
                () -> configured.sendHtml("to@olp.com", "Alice", "Hello", "<p>Body</p>"));
        assertTrue(err.isSmtpConfigured());
    }
}
