package com.olp.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for CurrencyService based on User Stories:
 * - US-PG01 & US-PG02: Multi-currency support and forex price conversion
 */
class CurrencyServiceTest {

    private CurrencyService currencyService;

    @BeforeEach
    void setUp() {
        currencyService = new CurrencyService();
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
