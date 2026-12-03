package com.olp.service;

import com.olp.dto.ReconciliationReportResponse;
import com.olp.repository.PaymentRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentMaintenanceServiceTest {

    @Mock private EntityManager entityManager;
    @Mock private PaymentAuditService audit;
    @Mock private ReconciliationService reconciliation;
    @Mock private PaymentRepository orders;
    @Mock private PaymentService payments;
    @Mock private Query query;

    private PaymentMaintenanceService service;

    @BeforeEach
    void setUp() {
        service = new PaymentMaintenanceService(entityManager, audit, reconciliation, orders, payments);
    }

    @Test
    void reconcileDaily_respectsAdvisoryLockAndAuditIdempotency() {
        when(entityManager.createNativeQuery(contains("pg_try_advisory_xact_lock"))).thenReturn(query);
        when(query.getSingleResult()).thenReturn(false);
        service.reconcileDaily();
        verifyNoInteractions(reconciliation);

        when(query.getSingleResult()).thenReturn(true);
        String id = "daily-reconciliation-" + LocalDate.now(ZoneOffset.UTC);
        when(audit.exists(id)).thenReturn(true);
        service.reconcileDaily();
        verifyNoInteractions(reconciliation);

        when(audit.exists(id)).thenReturn(false);
        ReconciliationReportResponse report = new ReconciliationReportResponse();
        when(reconciliation.generateReconciliationReport(argThat(u -> "admin".equals(u.getRole())))).thenReturn(report);
        service.reconcileDaily();
        verify(audit).record(eq(id), eq("reconciliation.daily"), argThat(m -> m.get("report") == report));
    }

    @Test
    void recoverExpired_refreshesEachExpiredOrderStatus() {
        when(orders.findExpiredOrderIds(any())).thenReturn(List.of("OLP-1", "OLP-2"));
        service.recoverExpired();
        verify(payments).getOrderStatus("OLP-1");
        verify(payments).getOrderStatus("OLP-2");
    }
}
