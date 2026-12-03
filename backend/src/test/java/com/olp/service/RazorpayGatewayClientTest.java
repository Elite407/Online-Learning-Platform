package com.olp.service;

import com.olp.dto.BankPayoutRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RazorpayGatewayClientTest {

    @Mock
    private PaymentAuditService journal;

    @Test
    void referencesTokensPayoutValidationAndReports() {
        RazorpayGatewayClient client = new RazorpayGatewayClient();

        String orderRef = client.createGatewayOrder(new BigDecimal("499.00"), "INR", "rcpt-1", "Java Course");
        assertTrue(orderRef.startsWith("OLP-"));
        assertEquals(16, orderRef.length());

        String refundRef = client.executeRefund("pay_1", new BigDecimal("100.00"), "Duplicate");
        assertTrue(refundRef.startsWith("RFD-"));
        assertEquals(16, refundRef.length());

        assertEquals("olp-qr-payment", client.getKeyId());

        for (String method : List.of("card", "upi", "netbanking", "wallet")) {
            assertTrue(client.createMethodToken(method).startsWith("simtok_"));
        }
        assertThrows(IllegalArgumentException.class, () -> client.createMethodToken("crypto"));

        assertTrue(client.linkBankAccount(new BankPayoutRequest("1234567890", "HDFC0001234", "HDFC Bank"), "Dr Smith")
                .startsWith("sim_bank_"));
        assertThrows(IllegalArgumentException.class,
                () -> client.linkBankAccount(new BankPayoutRequest("123", "HDFC0001234", "HDFC Bank"), "Dr Smith"));

        // transferPayout boundary & validation checks
        assertThrows(IllegalArgumentException.class,
                () -> client.transferPayout(null, BigDecimal.TEN, "INR", "k1"));
        assertThrows(IllegalArgumentException.class,
                () -> client.transferPayout("bad_tok", BigDecimal.TEN, "INR", "k1"));
        assertThrows(IllegalArgumentException.class,
                () -> client.transferPayout("sim_bank_1", new BigDecimal("-1"), "INR", "k1"));
        assertThrows(IllegalArgumentException.class,
                () -> client.transferPayout("sim_bank_1", BigDecimal.TEN, "USD", "k1"));

        String p1 = client.transferPayout("sim_bank_1", BigDecimal.ZERO, "INR", "key-1");
        String p2 = client.transferPayout("sim_upi_1", BigDecimal.TEN, "INR", "key-1");
        assertEquals(p1, p2);
        assertTrue(p1.startsWith("IMPS-SIM-"));

        String rev = client.reverseLateCapture("ORD-1", BigDecimal.TEN, "INR");
        assertTrue(rev.startsWith("RFD-LATE-"));

        // Null journal returns empty lists; attached journal delegates
        assertTrue(client.captureReports().isEmpty());
        assertTrue(client.refundReports().isEmpty());

        ReflectionTestUtils.setField(client, "journal", journal);
        when(journal.list("gateway.capture")).thenReturn(List.of(Map.of("orderId", "ORD-1")));
        when(journal.list("gateway.refund")).thenReturn(List.of(Map.of("refundId", "RFD-1")));
        assertEquals(1, client.captureReports().size());
        assertEquals(1, client.refundReports().size());
    }
}
