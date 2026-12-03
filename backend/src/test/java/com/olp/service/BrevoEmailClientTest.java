package com.olp.service;

import com.olp.exception.MailDeliveryException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.web.client.MockServerRestTemplateCustomizer;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class BrevoEmailClientTest {
    private final MockServerRestTemplateCustomizer customizer = new MockServerRestTemplateCustomizer();
    private final BrevoEmailClient client = new BrevoEmailClient(new RestTemplateBuilder(customizer),
            "test-api-key", "receipts@example.com", "Focotech");
    private final MockRestServiceServer server = customizer.getServer();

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
