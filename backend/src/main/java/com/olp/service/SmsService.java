package com.olp.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/** Sends verification codes using the configured SMS delivery provider. */
@Service
public class SmsService {

    private static final Logger log = LoggerFactory.getLogger(SmsService.class);
    private static final String TEXTBELT_ENDPOINT = "https://textbelt.com/text";

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    @Value("${app.sms.provider:${SMS_PROVIDER:disabled}}")
    private String provider = "disabled";

    @Value("${app.sms.textbelt.api-key:${TEXTBELT_API_KEY:}}")
    private String textbeltApiKey = "textbelt";

    @Value("${app.sms.webhook-url:${SMS_WEBHOOK_URL:}}")
    private String webhookUrl = "";


    public SmsService() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        this.objectMapper = new ObjectMapper();
    }

    public SmsService(HttpClient httpClient, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public void setTextbeltApiKey(String textbeltApiKey) {
        this.textbeltApiKey = textbeltApiKey;
    }

    public void setWebhookUrl(String webhookUrl) {
        this.webhookUrl = webhookUrl;
    }


    /**
     * Normalizes a phone number by removing spaces, dashes, dots, and parentheses.
     */
    public static String normalizePhoneNumber(String rawPhone) {
        if (rawPhone == null) {
            return null;
        }
        String cleaned = rawPhone.trim().replaceAll("[\\s\\-().]", "");
        return cleaned.isEmpty() ? null : cleaned;
    }

    /**
     * Sends a 6-digit password reset OTP to the given mobile number.
     */
    public void sendOtpSms(String phoneNumber, String recipientName, String otpCode, int expiryMinutes) {
        String normalized = normalizePhoneNumber(phoneNumber);
        String name = (recipientName != null && !recipientName.isBlank()) ? recipientName : "Learner";
        String body = String.format(
                "Focotech OLP: Hi %s, your verification code is %s. Valid for %d minutes. Do not share this code.",
                name, otpCode, expiryMinutes
        );

        String activeProvider = provider != null ? provider.trim().toLowerCase() : "disabled";

        switch (activeProvider) {
            case "textbelt" -> sendViaTextbelt(normalized, body);
            case "webhook" -> sendViaWebhook(normalized, body, otpCode, expiryMinutes);
            default -> throw new IllegalStateException("Configure an SMS delivery provider to send verification codes.");
        }
    }

    private void sendViaTextbelt(String phoneNumber, String message) {
        try {
            String key = (textbeltApiKey != null && !textbeltApiKey.isBlank()) ? textbeltApiKey.trim() : "textbelt";
            String payload = objectMapper.writeValueAsString(Map.of(
                    "phone", phoneNumber,
                    "message", message,
                    "key", key
            ));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(TEXTBELT_ENDPOINT))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode json = objectMapper.readTree(response.body());
            boolean success = json.path("success").asBoolean(false);

            if (!success) {
                String error = json.path("error").asText("Textbelt SMS delivery failed");
                handleDeliveryFailure("Textbelt", phoneNumber, error, null);
                return;
            }
            log.info("[SMS Auth] OTP SMS delivered via Textbelt to {}", phoneNumber);
        } catch (Exception ex) {
            handleDeliveryFailure("Textbelt", phoneNumber, ex.getMessage(), ex);
        }
    }

    private void sendViaWebhook(String phoneNumber, String message, String otpCode, int expiryMinutes) {
        if (webhookUrl == null || webhookUrl.isBlank()) {
            handleDeliveryFailure("Webhook", phoneNumber, "app.sms.webhook-url is not configured", null);
            return;
        }
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "phoneNumber", phoneNumber,
                    "message", message,
                    "otpCode", otpCode,
                    "expiryMinutes", expiryMinutes
            ));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(webhookUrl.trim()))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                handleDeliveryFailure("Webhook", phoneNumber, "HTTP " + response.statusCode(), null);
                return;
            }
            log.info("[SMS Auth] OTP SMS delivered via webhook to {}", phoneNumber);
        } catch (Exception ex) {
            handleDeliveryFailure("Webhook", phoneNumber, ex.getMessage(), ex);
        }
    }

    private void handleDeliveryFailure(String providerName, String phoneNumber, String reason, Exception ex) {
        throw new IllegalStateException(providerName + " SMS delivery failed.");
    }
}
