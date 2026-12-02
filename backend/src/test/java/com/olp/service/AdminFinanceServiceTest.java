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
}
