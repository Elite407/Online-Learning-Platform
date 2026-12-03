package com.olp.service;

import com.olp.entity.InstructorEarning;
import com.olp.entity.Payment;
import com.olp.entity.Refund;
import com.olp.entity.User;
import com.olp.repository.InstructorEarningRepository;
import com.olp.repository.RefundRepository;
import com.olp.repository.WalletRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoyaltyRefundServiceTest {

    @Mock private InstructorEarningRepository earnings;
    @Mock private WalletRepository locks;
    @Mock private PaymentAuditService audit;
    @Mock private RefundRepository refunds;
    @Mock private EntityManager entityManager;

    private RoyaltyRefundService service;
    private User instructor;
    private Payment payment;

    @BeforeEach
    void setUp() {
        service = new RoyaltyRefundService(earnings, locks, audit);
        ReflectionTestUtils.setField(service, "refunds", refunds);
        ReflectionTestUtils.setField(service, "entityManager", entityManager);

        instructor = new User("Ada", "ada@olp.test", "hash", "instructor");
        instructor.setId(5);
        payment = new Payment();
        payment.setId(100);
        payment.setOrderId("ORD-100");
        payment.setAmount(new BigDecimal("400.00"));
        payment.setWalletAmountUsed(new BigDecimal("100.00"));
        payment.setPlatformFee(new BigDecimal("100.00"));
    }

    @Test
    void adjust_updatesUnpaidHaltedInSettledPayoutAndAlreadyPaidEarningsProportionally() {
        when(audit.exists("royalty-adjustment-RFD-SKIP")).thenReturn(true);
        service.adjust(payment, new BigDecimal("500.00"), "RFD-SKIP");
        verify(earnings, never()).findByPaymentId(any());

        // Partial refund (250 of 500) on unpaid earning resets proportional net and keeps unpaid
        InstructorEarning unpaid = new InstructorEarning();
        unpaid.setId(1);
        unpaid.setInstructor(instructor);
        unpaid.setPayoutStatus("unpaid");
        when(earnings.findByPaymentId(100)).thenReturn(List.of(unpaid));

        service.adjust(payment, new BigDecimal("250.00"), "RFD-1");
        assertEquals(new BigDecimal("250.00"), unpaid.getGrossAmount());
        assertEquals(new BigDecimal("50.00"), unpaid.getPlatformCommission());
        assertEquals(new BigDecimal("200.00"), unpaid.getNetInstructorEarning());
        assertEquals("unpaid", unpaid.getPayoutStatus());
        verify(locks).lockStudent(5);
        verify(earnings).save(unpaid);
        verify(audit).record(eq("royalty-adjustment-RFD-1"), eq("royalty.refund"), any());

        // Full refund on halted earning that was actually included in a settled payout records debt + refunded_paid
        InstructorEarning haltedInPayout = new InstructorEarning();
        haltedInPayout.setId(2);
        haltedInPayout.setInstructor(instructor);
        haltedInPayout.setPayoutStatus("halted");
        when(earnings.findByPaymentId(100)).thenReturn(List.of(haltedInPayout));
        when(audit.list("payout.settled")).thenReturn(List.of(Map.of("earningIds", List.of(2))));

        service.adjust(payment, new BigDecimal("500.00"), "RFD-2");
        assertEquals("refunded_paid", haltedInPayout.getPayoutStatus());
        verify(audit).record(eq("royalty-debt-RFD-2"), eq("royalty.debt"), any());
    }

    @Test
    void debtRecoveredAndRepairProcessedRefunds_trackDebtAndRepairEligibleRefunds() {
        when(audit.list("royalty.debt")).thenReturn(List.of(
                Map.of("instructorId", 5, "amount", "300.00"),
                Map.of("instructorId", 99, "amount", "500.00")
        ));
        when(audit.list("royalty.recovered")).thenReturn(List.of(
                Map.of("instructorId", 5, "amount", "120.00")
        ));
        assertEquals(new BigDecimal("180.00"), service.debt(5));

        service.recovered(5, "UTR-1", BigDecimal.ZERO);
        verify(audit, never()).record(startsWith("royalty-recovered-"), any(), any());
        service.recovered(5, "UTR-1", new BigDecimal("50.00"));
        verify(audit).record(eq("royalty-recovered-UTR-1"), eq("royalty.recovered"), any());

        Refund rPending = new Refund(payment, "RFD-P", new BigDecimal("100.00"), "pending", "x");
        Refund rProcessed = new Refund(payment, "RFD-OK", new BigDecimal("100.00"), "processed", "x");
        when(refunds.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(rPending, rProcessed));
        when(entityManager.find(Payment.class, 100, LockModeType.PESSIMISTIC_WRITE)).thenReturn(payment);
        InstructorEarning e = new InstructorEarning();
        e.setId(3);
        e.setInstructor(instructor);
        e.setPayoutStatus("unpaid");
        when(earnings.findByPaymentId(100)).thenReturn(List.of(e));

        int repaired = service.repairProcessedRefunds();
        assertEquals(1, repaired);
        verify(entityManager).refresh(payment);

        ReflectionTestUtils.setField(service, "refunds", null);
        assertThrows(IllegalStateException.class, () -> service.repairProcessedRefunds());
    }
}
