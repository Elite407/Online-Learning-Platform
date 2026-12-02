package com.olp.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@Component
public class SupabasePhoneAuth {
    private final RestTemplate client;
    private final String url;
    private final String key;

    public SupabasePhoneAuth(RestTemplateBuilder builder,
            @Value("${app.supabase.url:${SUPABASE_URL:}}") String url,
            @Value("${app.supabase.publishable-key:${SUPABASE_PUBLISHABLE_KEY:}}") String key) {
        this.url = url.replaceAll("/+$", "");
        this.key = key;
        this.client = builder.setConnectTimeout(Duration.ofSeconds(3)).setReadTimeout(Duration.ofSeconds(8)).build();
    }

    public void send(String phone, boolean allowCreation) {
        post("otp", Map.of("phone", phone, "create_user", allowCreation, "channel", "sms"));
    }

    public UUID verify(String phone, String code) {
        JsonNode result = post("verify", Map.of("phone", phone, "token", code, "type", "sms"));
        JsonNode user = result == null ? null : result.path("user");
        if (user == null || user.path("phone_confirmed_at").asText("").isBlank()
                || !phone.substring(1).equals(user.path("phone").asText("").replaceFirst("^\\+", ""))) throw invalidCode();
        try {
            return UUID.fromString(user.path("id").asText());
        } catch (IllegalArgumentException e) {
            throw invalidCode();
        }
    }

    private JsonNode post(String operation, Map<String, ?> payload) {
        if (!url.startsWith("https://") || key.isBlank()) throw unavailable();
        HttpHeaders headers = new HttpHeaders();
        headers.set("apikey", key);
        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            return client.postForObject(URI.create(url + "/auth/v1/" + operation), new HttpEntity<>(payload, headers), JsonNode.class);
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 429) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait before trying again.");
            if (operation.equals("verify") && (e.getStatusCode().value() == 400 || e.getStatusCode().value() == 403 || e.getStatusCode().value() == 422)) throw invalidCode();
            throw unavailable();
        } catch (RestClientException e) {
            throw unavailable();
        }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Mobile verification is temporarily unavailable.");
    }

    private static ResponseStatusException invalidCode() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The code is invalid or expired.");
    }
}
