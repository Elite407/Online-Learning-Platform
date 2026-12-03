package com.olp.service;

import com.olp.entity.Course;
import com.olp.entity.CourseStatus;
import com.olp.entity.Payment;
import com.olp.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentSettlementServiceTest {

    @Mock
    private PaymentAuditService audit;

    private PaymentSettlementService service;
    private Payment payment;

    @BeforeEach
    void setUp() {
        service = new PaymentSettlementService(new CurrencyService(), audit);
        User stu = new User("Sam", "s@olp.com", "pw", "student", "active");
        Course course = new Course(stu, "Systems", "Desc", CourseStatus.PUBLISHED);
        payment = new Payment("ORD-9", stu, course, new BigDecimal("845.00"), "INR");
    }

    @Test
    void quoteRecordForOrderAndRefundCalculations_workAcrossCurrenciesAndBoundaries() {
        Map<String, Object> inr = service.quote(new BigDecimal("100.00"), null);
        assertEquals("INR", inr.get("providerCurrency"));
        assertEquals(new BigDecimal("100.00"), inr.get("providerAmount"));
        assertEquals(new BigDecimal("0.0000"), inr.get("fxRoundingInr"));

        Map<String, Object> usd = service.quote(new BigDecimal("845.00"), " usd ");
        assertEquals("USD", usd.get("providerCurrency"));
        assertEquals(new BigDecimal("10.00"), usd.get("providerAmount"));

        assertThrows(IllegalArgumentException.class, () -> service.quote(new BigDecimal("0.01"), "USD"));

        service.record("ORD-9", usd);
        verify(audit).record(eq("settlement-ORD-9"), eq("order.settlement"),
                argThat(m -> "ORD-9".equals(m.get("orderId")) && "USD".equals(m.get("providerCurrency"))));

        when(audit.exists("settlement-ORD-9")).thenReturn(false);
        Map<String, Object> fallback = service.forOrder(payment);
        assertEquals("INR", fallback.get("providerCurrency"));
        assertEquals(new BigDecimal("845.00"), fallback.get("providerAmount"));

        when(audit.exists("settlement-ORD-9")).thenReturn(true);
        when(audit.get("settlement-ORD-9")).thenReturn(Map.of("providerCurrency", "USD", "providerAmount", "10.00"));
        Map<String, Object> refRec = service.refundRecord(payment, "RFD-1", new BigDecimal("422.50"));
        assertEquals("ORD-9", refRec.get("orderId"));
        assertEquals("RFD-1", refRec.get("refundId"));
        assertEquals("USD", refRec.get("providerCurrency"));
        assertEquals(new BigDecimal("5.00"), refRec.get("providerAmount"));

        // Over-refund caps at original providerAmount; zero-cash payment yields ZERO
        assertEquals(new BigDecimal("10.00"), service.refundProviderAmount(payment, new BigDecimal("2000.00")));
        payment.setAmount(BigDecimal.ZERO);
        assertEquals(BigDecimal.ZERO, service.refundProviderAmount(payment, new BigDecimal("100.00")));
    }
}
