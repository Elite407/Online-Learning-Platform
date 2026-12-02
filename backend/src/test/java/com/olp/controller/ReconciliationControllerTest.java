package com.olp.controller;

import com.olp.dto.ReconciliationReportResponse;
import com.olp.entity.User;
import com.olp.service.ReconciliationService;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for ReconciliationController (FR-PG12, FR-A23).
 */
@ExtendWith(MockitoExtension.class)
class ReconciliationControllerTest {

    @Mock
    private ReconciliationService reconciliationService;

    @InjectMocks
    private ReconciliationController reconciliationController;

    private User admin;

    @BeforeEach
    void setUp() {
        admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);
    }

    @Test
    @DisplayName("GET /api/payments/reconciliation/report returns 200 with reconciliation report")
    void testGetReconciliationReport_Success() {
        ReconciliationReportResponse report = new ReconciliationReportResponse(
                10L, 8L, 1L, 1L,
                new BigDecimal("5000.00"), new BigDecimal("499.00"),
                new BigDecimal("4501.00"), new BigDecimal("3600.00"),
                new BigDecimal("200.00"), BigDecimal.ZERO,
                0, "BALANCED",
                LocalDateTime.now(), java.util.Collections.emptyList()
        );

        when(reconciliationService.generateReconciliationReport(admin)).thenReturn(report);

        ResponseEntity<ReconciliationReportResponse> response = reconciliationController.getReconciliationReport(admin);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("BALANCED", response.getBody().getStatus());
        assertEquals(new BigDecimal("5000.00"), response.getBody().getGrossCapturedVolume());
    }
}
