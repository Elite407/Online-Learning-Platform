package com.olp.controller;

import com.olp.dto.RefundRequest;
import com.olp.dto.RefundResponse;
import com.olp.entity.User;
import com.olp.service.ExceptionalRefundService;
import com.olp.service.RefundService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests for RefundController (FR-PG05, FR-PG06, FR-A24).
 */
@ExtendWith(MockitoExtension.class)
class RefundControllerTest {

    @Mock
    private RefundService refundService;

    @Mock
    private ExceptionalRefundService exceptionalRefundService;

    @InjectMocks
    private RefundController refundController;

    private User student;
    private User admin;

    @BeforeEach
    void setUp() {
        student = new User("Alice", "alice@example.com", "hash", "student", "active");
        student.setId(101);

        admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);
    }

    @Test
    @DisplayName("POST /api/payments/refunds/initiate returns 200 with refund response")
    void testInitiateRefund_Success() {
        RefundRequest request = new RefundRequest("OLP-12345", new BigDecimal("499.00"), "Reason");
        RefundResponse expected = new RefundResponse(
                "RFD-001", "TXN-001", "OLP-12345", 1, "Java Course",
                new BigDecimal("499.00"), "processed", "Reason", true, LocalDateTime.now()
        );

        when(exceptionalRefundService.submit(eq(student), any(RefundRequest.class))).thenReturn(expected);

        ResponseEntity<RefundResponse> response = refundController.initiateRefund(student, request);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("RFD-001", response.getBody().getRefundId());
        assertEquals(new BigDecimal("499.00"), response.getBody().getAmount());
    }

    @Test
    @DisplayName("GET /api/payments/refunds/all returns 200 with list of refunds for admin")
    void testGetAllRefunds_Success() {
        RefundResponse resp = new RefundResponse(
                "RFD-001", "TXN-001", "OLP-12345", 1, "Java Course",
                new BigDecimal("499.00"), "processed", "Reason", true, LocalDateTime.now()
        );

        when(refundService.getAllRefunds(admin)).thenReturn(List.of(resp));

        ResponseEntity<List<RefundResponse>> response = refundController.getAllRefunds(admin);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, response.getBody().size());
        assertEquals("RFD-001", response.getBody().get(0).getRefundId());
    }
}
