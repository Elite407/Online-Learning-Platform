package com.olp.service;

import com.olp.exception.MailDeliveryException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.web.client.MockServerRestTemplateCustomizer;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class BrevoEmailClientTest {

    private final MockServerRestTemplateCustomizer customizer = new MockServerRestTemplateCustomizer();
    private final BrevoEmailClient client = new BrevoEmailClient(new RestTemplateBuilder(customizer),
            "test-api-key", "receipts@example.com", "Focotech");
    private final MockRestServiceServer server = customizer.getServer();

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

    @Test
    void sendsVerifiedSenderAndUtf8HtmlAttachmentInApiPayload() {
        String attachment = "<html><style>body{color:#2453e0}</style>₹118.00</html>";
        server.expect(requestTo("https://api.brevo.com/v3/smtp/email"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("api-key", "test-api-key"))
                .andExpect(jsonPath("$.sender.email").value("receipts@example.com"))
                .andExpect(jsonPath("$.to[0].email").value("student@example.com"))
                .andExpect(jsonPath("$.attachment[0].name").value("Invoice-1.html"))
                .andExpect(jsonPath("$.attachment[0].content").value(Base64.getEncoder()
                        .encodeToString(attachment.getBytes(StandardCharsets.UTF_8))))
                .andRespond(withSuccess("{\"messageId\":\"test-id\"}", MediaType.APPLICATION_JSON));
        client.sendHtmlWithAttachment("student@example.com", "Student", "Invoice", "<p>Paid</p>", "Invoice-1.html", attachment);
        server.verify();
    }

    @Test
    void otpRequestsHaveNoAttachmentAndProviderFailuresAreReported() {
        server.expect(requestTo("https://api.brevo.com/v3/smtp/email"))
                .andExpect(jsonPath("$.attachment").doesNotExist())
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertThrows(MailDeliveryException.class, () -> client.sendHtml("student@example.com", "Student", "OTP", "123456"));
        server.verify();
    }

    @Test
    void missingApiKeyDoesNotMakeAnHttpRequest() {
        BrevoEmailClient missing = new BrevoEmailClient(new RestTemplateBuilder(), "", "receipts@example.com", "Focotech");
        assertFalse(missing.isConfigured());
        assertThrows(MailDeliveryException.class, () -> missing.sendHtmlWithAttachment(
                "student@example.com", "Student", "Invoice", "Paid", "Invoice.html", "Receipt"));
    }

    @Test
    void emailServiceStartsWithoutAnSmtpBeanForApiOnlyDeployment() {
        new ApplicationContextRunner().withUserConfiguration(EmailService.class)
                .withBean(BrevoEmailClient.class, () -> client)
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    assertFalse(context.getBean(EmailService.class).isSmtpConfigured());
                });
    }
}