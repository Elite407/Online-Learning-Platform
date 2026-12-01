package com.olp.service;

import org.junit.jupiter.api.Test;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.*;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class SupabasePhoneAuthTest {
    @Test void verifiesPhoneOwnershipAgainstProviderResponse() {
        var server = new AtomicReference<MockRestServiceServer>();
        var auth = new SupabasePhoneAuth(new RestTemplateBuilder().additionalCustomizers(
                client -> server.set(MockRestServiceServer.bindTo(client).build())), "https://fixture.example", "fixture");
        String phone = "+15555550123";
        UUID subject = UUID.randomUUID();
        server.get().expect(requestTo("https://fixture.example/auth/v1/otp")).andExpect(method(HttpMethod.POST))
                .andExpect(header("apikey", "fixture")).andExpect(jsonPath("$.create_user").value(false)).andRespond(withSuccess());
        server.get().expect(requestTo("https://fixture.example/auth/v1/verify")).andRespond(withSuccess(
                "{\"user\":{\"id\":\"" + subject + "\",\"phone\":\"15555550123\",\"phone_confirmed_at\":\"2026-12-01T12:00:00Z\"}}",MediaType.APPLICATION_JSON));
        server.get().expect(requestTo("https://fixture.example/auth/v1/verify")).andRespond(withSuccess(
                "{\"user\":{\"phone\":\"15555550124\",\"phone_confirmed_at\":\"2026-12-01T12:00:00Z\"}}",MediaType.APPLICATION_JSON));
        auth.send(phone,false);
        assertEquals(subject,auth.verify(phone,"123456"));
        assertThrows(ResponseStatusException.class,()->auth.verify(phone,"123456"));
        server.get().verify();
    }
}
