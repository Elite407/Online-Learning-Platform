package com.olp.service;

import com.olp.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CurrencyServiceTest {

    @Mock
    private PaymentAuditService audit;

    private CurrencyService service;
    private CurrencyService currencyService;
    private User admin;
    private User student;

    @BeforeEach
    void setUp() {
        service = new CurrencyService();
        ReflectionTestUtils.setField(service, "audit", audit);
        currencyService = new CurrencyService();
        admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(1);
        student = new User("Student", "s@olp.test", "hash", "student");
        student.setId(2);
    }

    @Test
    void supportedCurrenciesConvertAndUpdateRate_enforceAdminPrecisionAndOverlayAuditRates() {
        when(audit.list("currency.rate")).thenReturn(List.of());
        Map<String, Object> defaults = service.getSupportedCurrencies();
        assertEquals("INR", defaults.get("baseCurrency"));
        assertEquals("2026-11-01T00:00:00", defaults.get("lastRefreshedAt"));

        // Convert valid & invalid inputs
        Map<String, Object> usd = service.convertFromInr(new BigDecimal("845.00"), "usd");
        assertEquals("USD", usd.get("targetCurrency"));
        assertEquals("$", usd.get("currencySymbol"));
        assertEquals(new BigDecimal("10.00"), usd.get("convertedAmount"));
        assertEquals("$10.00", usd.get("formatted"));

        assertThrows(IllegalArgumentException.class, () -> service.convertFromInr(new BigDecimal("-1"), "USD"));
        assertThrows(IllegalArgumentException.class, () -> service.convertFromInr(null, "USD"));
        assertThrows(IllegalArgumentException.class, () -> service.convertFromInr(BigDecimal.TEN, "JPY"));

        // Update rate guards
        assertThrows(AccessDeniedException.class, () -> service.updateRate(student, "USD", new BigDecimal("85.00")));
        assertThrows(IllegalArgumentException.class, () -> service.updateRate(admin, "INR", new BigDecimal("1.00")));
        assertThrows(IllegalArgumentException.class, () -> service.updateRate(admin, "JPY", new BigDecimal("0.60")));
        assertThrows(IllegalArgumentException.class, () -> service.updateRate(admin, "USD", BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> service.updateRate(admin, "USD", new BigDecimal("1.1234567")));

        when(audit.list("currency.rate")).thenReturn(List.of(
                Map.of("currency", "USD", "rate", "85.00", "recordedAt", "2026-11-15T12:00:00")
        ));
        Map<String, Object> updated = service.updateRate(admin, "usd", new BigDecimal("85.00"));
        verify(audit).record(startsWith("fx-"), eq("currency.rate"), any());
        assertEquals("2026-11-15T12:00:00", updated.get("lastRefreshedAt"));
        @SuppressWarnings("unchecked")
        Map<String, BigDecimal> rates = (Map<String, BigDecimal>) updated.get("ratesAgainstInr");
        assertEquals(new BigDecimal("85.00"), rates.get("USD"));
    }

    @Test
    @DisplayName("US-PG01: getSupportedCurrencies returns list of supported currency rates & symbols")
    void testGetSupportedCurrencies_ReturnsRatesAndSymbols() {
        Map<String, Object> result = currencyService.getSupportedCurrencies();

        assertNotNull(result);
        assertEquals("INR", result.get("baseCurrency"));
        assertTrue(result.containsKey("ratesAgainstInr"));
        assertTrue(result.containsKey("symbols"));
    }

    @Test
    @DisplayName("US-PG01: convertFromInr correctly converts INR amount to USD")
    void testConvertFromInr_USD_CalculatesCorrectAmount() {
        // ₹8450 at rate 84.50 -> $100.00
        Map<String, Object> conversion = currencyService.convertFromInr(new BigDecimal("8450.00"), "USD");

        assertNotNull(conversion);
        assertEquals("USD", conversion.get("targetCurrency"));
        assertEquals("$", conversion.get("currencySymbol"));
        assertEquals(new BigDecimal("100.00"), conversion.get("convertedAmount"));
        assertEquals("$100.00", conversion.get("formatted"));
    }

    @Test
    @DisplayName("US-PG01: convertFromInr correctly converts INR amount to EUR")
    void testConvertFromInr_EUR_CalculatesCorrectAmount() {
        // ₹9180 at rate 91.80 -> €100.00
        Map<String, Object> conversion = currencyService.convertFromInr(new BigDecimal("9180.00"), "EUR");

        assertNotNull(conversion);
        assertEquals("EUR", conversion.get("targetCurrency"));
        assertEquals("€", conversion.get("currencySymbol"));
        assertEquals(new BigDecimal("100.00"), conversion.get("convertedAmount"));
    }

    @Test
    @DisplayName("US-PG01: Attempting to convert to unsupported currency throws IllegalArgumentException")
    void testConvertFromInr_UnsupportedCurrency_ThrowsException() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> currencyService.convertFromInr(new BigDecimal("1000.00"), "XYZ"));
        assertTrue(ex.getMessage().contains("Unsupported currency"));
    }
}
