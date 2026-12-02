package com.olp.controller;

import com.olp.dto.InstructorEarningsResponse;
import com.olp.entity.User;
import com.olp.service.InstructorPayoutService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for InstructorPayoutController (FR-PG07, FR-A26).
 */
@ExtendWith(MockitoExtension.class)
class InstructorPayoutControllerTest {

    @Mock
    private InstructorPayoutService payoutService;

    @InjectMocks
    private InstructorPayoutController payoutController;

    private User instructor;
    private User admin;

    @BeforeEach
    void setUp() {
        instructor = new User("Dr. Sarah Chen", "sarah@instructor.com", "hash", "instructor", "active");
        instructor.setId(201);

        admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);
    }

    @Test
    @DisplayName("GET /api/payments/instructor/earnings returns earnings breakdown")
    void testGetMyEarnings_Success() {
        InstructorEarningsResponse report = new InstructorEarningsResponse(
                201, "Dr. Sarah Chen", new BigDecimal("1000.00"),
                new BigDecimal("200.00"), new BigDecimal("800.00"),
                new BigDecimal("0.00"), Collections.emptyList()
        );

        when(payoutService.getEarningsReport(instructor)).thenReturn(report);

        ResponseEntity<InstructorEarningsResponse> response = payoutController.getMyEarnings(instructor);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals(new BigDecimal("800.00"), response.getBody().getNetTakeHomeEarnings());
        assertEquals(new BigDecimal("1000.00"), response.getBody().getLifetimeGrossRevenue());
    }

    @Test
    @DisplayName("POST /api/payments/instructor/payouts/{earningId}/settle settles payout")
    void testSettlePayout_Success() {
        ResponseEntity<Map<String, String>> response = payoutController.settlePayout(admin, 10);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("Payout settled successfully", response.getBody().get("message"));
        assertEquals("10", response.getBody().get("earningId"));
        verify(payoutService).settleEarningPayout(admin, 10);
    }
}
