package com.olp.service;

import com.olp.dto.AdminTransactionRecordResponse;
import com.olp.entity.*;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminFinanceServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private RefundRepository refundRepository;
    @Mock private InstructorEarningRepository earningRepository;
    @Mock private ExceptionalRefundService exceptionalRefundService;
    @Mock private PaymentPolicyService paymentPolicyService;
    @Mock private InstructorPayoutService instructorPayoutService;
    @Mock private AdminAuditService adminAuditService;

    private AdminFinanceService service;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new AdminFinanceService(
                paymentRepository, refundRepository, earningRepository,
                exceptionalRefundService, paymentPolicyService, instructorPayoutService, adminAuditService);
        admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);
    }

    @Test
    void getAllTransactions_CombinesAndFiltersRecords() {
        User student = new User("Alice", "alice@olp.com", "hash", "student", "active");
        Course course = new Course(admin, "Spring", "Desc", CourseStatus.PUBLISHED);
        Payment p = new Payment("ORD-1", student, course, new BigDecimal("999.00"), "INR");
        p.setStatus("success");
        p.setId(10);

        Refund r = new Refund(p, "rfnd_1", new BigDecimal("500.00"), "processed", "Duplicate");
        r.setId(20);

        when(paymentRepository.findAll()).thenReturn(List.of(p));
        when(refundRepository.findAll()).thenReturn(List.of(r));
        when(earningRepository.findAll()).thenReturn(List.of());

        List<AdminTransactionRecordResponse> all = service.getAllTransactions(null, null, null);
        assertEquals(2, all.size());

        List<AdminTransactionRecordResponse> onlyRefunds = service.getAllTransactions("REFUND", null, null);
        assertEquals(1, onlyRefunds.size());
        assertEquals("rfnd_1", onlyRefunds.get(0).getReferenceId());
    }

    @Test
    void haltAndUnhaltPayout_LogsAudit() {
        Map<String, String> haltRes = service.haltPayout(admin, 5, "Chargeback dispute");
        assertEquals("halted", haltRes.get("status"));
        verify(instructorPayoutService).haltEarningPayout(admin, 5, "Chargeback dispute");
        verify(adminAuditService).recordLog(eq(admin), eq("PAYOUT_HALTED"), eq("INSTRUCTOR_EARNING"),
                eq("5"), anyString(), anyString(), isNull(), eq("halted"), isNull());

        Map<String, String> unhaltRes = service.unhaltPayout(admin, 5, "Resolved");
        assertEquals("unpaid", unhaltRes.get("status"));
        verify(instructorPayoutService).unhaltEarningPayout(admin, 5, "Resolved");
    }

    @Test
    void exceptionalRefundsPricingPolicySettleSearchAndUnconfiguredGuards() {
        // PAYOUT + status + search filters across name/email/course/reference
        User student = new User("Alice", "alice@olp.com", "hash", "student", "active");
        Course course = new Course(admin, "Cloud Security", "Desc", CourseStatus.PUBLISHED);
        Payment p = new Payment("ORD-55", student, course, new BigDecimal("500.00"), "INR");
        p.setStatus("success");
        p.setCreatedAt(java.time.LocalDateTime.now().minusDays(1));
        InstructorEarning earning = new InstructorEarning(admin, course, p,
                new BigDecimal("500.00"), new BigDecimal("100.00"), new BigDecimal("400.00"));
        earning.setId(77);
        earning.setPayoutStatus("unpaid");
        earning.setCreatedAt(java.time.LocalDateTime.now());

        when(earningRepository.findAll()).thenReturn(List.of(earning));
        List<AdminTransactionRecordResponse> payouts = service.getAllTransactions("payout", "UNPAID", "security");
        assertEquals(1, payouts.size());
        assertEquals("EARNING-77", payouts.get(0).getReferenceId());
        assertTrue(service.getAllTransactions("PAYOUT", "halted", null).isEmpty());
        assertEquals(1, service.getAllTransactions("PAYOUT", null, "admin@olp.com").size());

        // Exceptional refund queue & decision
        com.olp.dto.PaymentSimulationDtos.RefundQueueResponse qResp =
                new com.olp.dto.PaymentSimulationDtos.RefundQueueResponse(List.of(), 0, 0L, null);
        when(exceptionalRefundService.queue(admin, "pending", "", 0, 10)).thenReturn(qResp);
        assertSame(qResp, service.getExceptionalRefundQueue(admin, "pending", "", 0, 10));

        when(exceptionalRefundService.decide(admin, "OLP-1", "approved", "Valid", new BigDecimal("500.00")))
                .thenReturn(Map.of("decision", "approved"));
        assertEquals("approved", service.decideExceptionalRefund(
                admin, "OLP-1", "approved", "Valid", new BigDecimal("500.00")).get("decision"));
        verify(adminAuditService).recordLog(eq(admin), eq("EXCEPTIONAL_REFUND_DECIDED"), eq("REFUND"),
                eq("OLP-1"), anyString(), anyString(), isNull(), eq("approved"), isNull());

        // Pricing policy & settle payout & default halt reason
        when(paymentPolicyService.current()).thenReturn(Map.of("taxRate", "0.18"));
        assertEquals("0.18", service.getPricingPolicy().get("taxRate"));

        assertThrows(IllegalArgumentException.class, () -> service.updatePricingPolicy(admin, null));
        com.olp.dto.PaymentSimulationDtos.PaymentPolicyUpdateRequest polReq =
                new com.olp.dto.PaymentSimulationDtos.PaymentPolicyUpdateRequest(
                        new BigDecimal("0.20"), new BigDecimal("0.18"), new BigDecimal("599.00"));
        when(paymentPolicyService.update(admin, new BigDecimal("0.20"), new BigDecimal("0.18"), new BigDecimal("599.00")))
                .thenReturn(Map.of("defaultPrice", "599.00"));
        assertEquals("599.00", service.updatePricingPolicy(admin, polReq).get("defaultPrice"));
        verify(adminAuditService).recordLog(eq(admin), eq("PRICING_POLICY_UPDATED"), eq("FINANCE_POLICY"),
                eq("PLATFORM"), anyString(), anyString(), isNull(), anyString(), isNull());

        Map<String, String> settled = service.settlePayout(admin, 77);
        assertEquals("77", settled.get("earningId"));
        verify(instructorPayoutService).settleEarningPayout(admin, 77);
        verify(adminAuditService).recordLog(eq(admin), eq("PAYOUT_SETTLED"), eq("INSTRUCTOR_EARNING"),
                eq("77"), anyString(), anyString(), isNull(), eq("paid"), isNull());

        service.haltPayout(admin, 77, "   ");
        verify(instructorPayoutService).haltEarningPayout(admin, 77, "Policy review hold");

        // Null optional collaborator guards
        AdminFinanceService minimal = new AdminFinanceService(
                paymentRepository, refundRepository, earningRepository, null, null, null, null);
        assertThrows(IllegalStateException.class, () -> minimal.getExceptionalRefundQueue(admin, "pending", "", 0, 10));
        assertThrows(IllegalStateException.class, () -> minimal.decideExceptionalRefund(admin, "1", "approved", "r", BigDecimal.TEN));
        assertThrows(IllegalStateException.class, minimal::getPricingPolicy);
        assertThrows(IllegalStateException.class, () -> minimal.updatePricingPolicy(admin, polReq));
        assertThrows(IllegalStateException.class, () -> minimal.settlePayout(admin, 1));
        assertThrows(IllegalStateException.class, () -> minimal.haltPayout(admin, 1, "r"));
        assertThrows(IllegalStateException.class, () -> minimal.unhaltPayout(admin, 1, "r"));
    }
}
