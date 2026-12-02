package com.olp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SmsServiceTest {

    @Test
    void testNormalizePhoneNumber_StripsFormatting() {
        assertEquals("+919876543210", SmsService.normalizePhoneNumber(" +91 98765-43210 "));
        assertEquals("9876543210", SmsService.normalizePhoneNumber("(987) 654.3210"));
        assertNull(SmsService.normalizePhoneNumber("   "));
        assertNull(SmsService.normalizePhoneNumber(null));
    }

    @Test
    void testConsoleProviderCannotSendLiveCodes() {
        SmsService service = new SmsService();
        service.setProvider("console");
        assertThrows(IllegalStateException.class, () -> service.sendOtpSms("+919876543210", "Dhruvam", "123456", 10));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testTextbeltProvider_SendsPostAndHandlesSuccess() throws Exception {
        HttpClient mockClient = mock(HttpClient.class);
        HttpResponse<String> mockResponse = mock(HttpResponse.class);
        when(mockResponse.body()).thenReturn("{\"success\":true,\"textId\":\"123\"}");
        when(mockClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(mockResponse);

        SmsService service = new SmsService(mockClient, new ObjectMapper());
        service.setProvider("textbelt");
        service.setTextbeltApiKey("textbelt");

        assertDoesNotThrow(() -> service.sendOtpSms("+919876543210", "Dhruvam", "123456", 10));
        verify(mockClient, times(1)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testTextbeltProvider_FailOnErrorTrue_ThrowsWhenQuotaExceeded() throws Exception {
        HttpClient mockClient = mock(HttpClient.class);
        HttpResponse<String> mockResponse = mock(HttpResponse.class);
        when(mockResponse.body()).thenReturn("{\"success\":false,\"error\":\"Only one test text message is allowed per day.\"}");
        when(mockClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(mockResponse);

        SmsService service = new SmsService(mockClient, new ObjectMapper());
        service.setProvider("textbelt");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> service.sendOtpSms("+919876543210", "Dhruvam", "123456", 10));
        assertTrue(ex.getMessage().contains("Textbelt"));
    }
}
