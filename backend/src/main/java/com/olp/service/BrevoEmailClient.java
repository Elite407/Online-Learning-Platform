package com.olp.service;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.olp.exception.MailDeliveryException;

/** HTTPS email transport for hosts, such as Render free services, that block SMTP ports. */
@Component
public class BrevoEmailClient {
    private static final String SEND_URL = "https://api.brevo.com/v3/smtp/email";

    private final RestTemplate client;
    private final String apiKey;
    private final String fromAddress;
    private final String fromName;

    public BrevoEmailClient(
            RestTemplateBuilder builder,
            @Value("${app.mail.brevo-api-key:${BREVO_API_KEY:}}") String apiKey,
            @Value("${app.mail.from-address:${MAIL_FROM_ADDRESS:}}") String fromAddress,
            @Value("${app.mail.from-name:${MAIL_FROM_NAME:Focotech}}") String fromName) {
        this.client = builder
                .setConnectTimeout(Duration.ofSeconds(5))
                .setReadTimeout(Duration.ofSeconds(10))
                .build();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.fromAddress = fromAddress == null ? "" : fromAddress.trim();
        this.fromName = fromName == null || fromName.isBlank() ? "Focotech" : fromName.trim();
    }

    public boolean isConfigured() {
        return !apiKey.isBlank() && !fromAddress.isBlank();
    }

    public void sendHtml(String toAddress, String toName, String subject, String html) {
        if (!isConfigured()) {
            throw new MailDeliveryException("HTTPS email delivery is not configured.", false);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("api-key", apiKey);
        Map<String, Object> payload = Map.of(
                "sender", Map.of("email", fromAddress, "name", fromName),
                "to", List.of(Map.of(
                        "email", toAddress,
                        "name", toName == null || toName.isBlank() ? toAddress : toName.trim())),
                "subject", subject,
                "htmlContent", html);
        try {
            client.postForEntity(SEND_URL, new HttpEntity<>(payload, headers), String.class);
        } catch (RestClientException ex) {
            throw new MailDeliveryException("Email provider rejected or could not deliver the request.", true);
        }
    }
}
