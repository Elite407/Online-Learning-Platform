package com.olp.service;

import com.olp.dto.PayoutDetailResponse;
import com.olp.dto.PayoutHistoryResponse;
import com.olp.dto.PayoutStatusSummaryDto;
import com.olp.entity.Course;
import com.olp.entity.InstructorEarning;
import com.olp.entity.InstructorPayout;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.entity.WebhookEvent;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.InstructorEarningRepository;
import com.olp.repository.InstructorPayoutRepository;
import com.olp.repository.UserRepository;
import com.olp.repository.WebhookEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InstructorPayoutHistoryServiceTest {

    @Mock private InstructorPayoutRepository payoutRepository;
    @Mock private InstructorEarningRepository earningRepository;
    @Mock private WebhookEventRepository webhookEventRepository;
    @Mock private PaymentAuditService paymentAuditService;
    @Mock private UserRepository userRepository;

    private InstructorPayoutHistoryService service;
    private User instructor;
    private User admin;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new InstructorPayoutHistoryService(
                payoutRepository, earningRepository, webhookEventRepository, paymentAuditService, userRepository);
        instructor = new User("Dr. Knuth", "knuth@olp.test", "hash", "instructor");
        instructor.setId(7);
        admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(1);
        student = new User("Student", "student@olp.test", "hash", "student");
        student.setId(20);
        course = new Course(instructor, "Graph Algorithms", "Desc", (com.olp.entity.CourseStatus) null);
        course.setId(40);
    }

    private InstructorEarning earning(Integer id, String payoutStatus, String paymentStatus, String net) {
        Payment p = new Payment();
        p.setId(id + 100);
        p.setOrderId("ORD-" + id);
        p.setStatus(paymentStatus);
        InstructorEarning e = new InstructorEarning(instructor, course, p,
                new BigDecimal(net).add(new BigDecimal("50")), new BigDecimal("50"), new BigDecimal(net));
        e.setId(id);
        e.setPayoutStatus(payoutStatus);
        e.setCreatedAt(LocalDateTime.of(2026, 11, 10, 12, 0));
        return e;
    }

    private InstructorPayout payout(Integer id, String ref, String status, String amount, List<Integer> eIds, LocalDateTime date) {
        InstructorPayout p = new InstructorPayout();
        p.setId(id);
        p.setInstructor(instructor);
        p.setGatewayReference(ref);
        p.setStatus(status);
        p.setAmount(new BigDecimal(amount));
        p.setGrossRoyalty(new BigDecimal(amount));
        p.setWithholdingAmount(BigDecimal.ZERO);
        p.setRefundDebtRecovered(BigDecimal.ZERO);
        p.setBankName("HDFC Bank");
        p.setMaskedAccount("•••• 6789");
        p.setEarningIdList(eIds);
        p.setPayoutDate(date);
        return p;
    }

    @Test
    void resolveUser_andStaticStatusMappers_coverAllEventsAndStatuses() {
        TestingAuthenticationToken unauth = new TestingAuthenticationToken("u", "p");
        unauth.setAuthenticated(false);
        assertThrows(AccessDeniedException.class, () -> service.resolveUser(null));
        assertThrows(AccessDeniedException.class, () -> service.resolveUser(unauth));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken(instructor, null, List.of())));

        when(userRepository.findByEmail("knuth@olp.test")).thenReturn(Optional.of(instructor));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken("knuth@olp.test", null, List.of())));

        assertEquals("pending", InstructorPayoutHistoryService.mapWebhookEventToStatus("payout.pending"));
        assertEquals("pending", InstructorPayoutHistoryService.mapWebhookEventToStatus("payout.processing"));
        assertEquals("successful", InstructorPayoutHistoryService.mapWebhookEventToStatus("payout.successful"));
        assertEquals("failed", InstructorPayoutHistoryService.mapWebhookEventToStatus("payout.failed"));
        assertEquals("delayed", InstructorPayoutHistoryService.mapWebhookEventToStatus("payout.delayed"));
        assertThrows(IllegalArgumentException.class, () -> InstructorPayoutHistoryService.mapWebhookEventToStatus(null));
        assertThrows(IllegalArgumentException.class, () -> InstructorPayoutHistoryService.mapWebhookEventToStatus("unknown"));

        assertEquals("paid", InstructorPayoutHistoryService.mapCanonicalToEarningStatus("successful"));
        assertEquals("failed", InstructorPayoutHistoryService.mapCanonicalToEarningStatus("failed"));
        assertEquals("delayed", InstructorPayoutHistoryService.mapCanonicalToEarningStatus("delayed"));
        assertEquals("halted", InstructorPayoutHistoryService.mapCanonicalToEarningStatus("held"));
        assertEquals("processing", InstructorPayoutHistoryService.mapCanonicalToEarningStatus("pending"));

        assertEquals("successful", InstructorPayoutHistoryService.normalizeStatus("settled"));
        assertEquals("failed", InstructorPayoutHistoryService.normalizeStatus("reversed"));
        assertEquals("delayed", InstructorPayoutHistoryService.normalizeStatus("delayed"));
        assertEquals("held", InstructorPayoutHistoryService.normalizeStatus("disputed_paid"));
        assertEquals("pending", InstructorPayoutHistoryService.normalizeStatus("  "));
        assertEquals("pending", InstructorPayoutHistoryService.normalizeStatus("unmapped"));
    }

    @Test
    void recordAndWebhookSync_handleIdempotencyDisputeGuardsAndMonotonicTransitions() {
        assertNull(service.recordSettledPayout(null, "REF", BigDecimal.TEN, BigDecimal.TEN,
                BigDecimal.ZERO, BigDecimal.ZERO, "HDFC", "HDFC0001234", "•••• 1234", List.of(1)));
        assertNull(service.recordSettledPayout(instructor, " ", BigDecimal.TEN, BigDecimal.TEN,
                BigDecimal.ZERO, BigDecimal.ZERO, "HDFC", "HDFC0001234", "•••• 1234", List.of(1)));

        InstructorPayout existing = payout(1, "REF-1", "successful", "500.00", List.of(1), LocalDateTime.now());
        when(payoutRepository.findByGatewayReference("REF-1")).thenReturn(Optional.of(existing));
        assertSame(existing, service.recordSettledPayout(instructor, "REF-1", BigDecimal.TEN, BigDecimal.TEN,
                BigDecimal.ZERO, BigDecimal.ZERO, "HDFC", "HDFC0001234", "•••• 1234", List.of(1)));

        when(payoutRepository.findByGatewayReference("  REF-NEW ")).thenReturn(Optional.empty());
        when(payoutRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        InstructorPayout created = service.recordSettledPayout(instructor, "  REF-NEW ", new BigDecimal("450.555"),
                new BigDecimal("500"), new BigDecimal("49.445"), BigDecimal.ZERO, "HDFC", "HDFC0001234", "•••• 1234", List.of(1, 2));
        assertEquals("REF-NEW", created.getGatewayReference());
        assertEquals(new BigDecimal("450.56"), created.getAmount());
        assertEquals("successful", created.getStatus());

        // Webhook update rejects unknown reference, active dispute, and monotonic downgrades
        when(payoutRepository.findByGatewayReferenceForUpdate("MISSING")).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> service.applyPayoutWebhookByReference("MISSING", "payout.successful", "evt-0", null));

        InstructorPayout disputed = payout(2, "REF-HOLD", "held", "300", List.of(), LocalDateTime.now());
        disputed.setDisputeActive(true);
        when(payoutRepository.findByGatewayReferenceForUpdate("REF-HOLD")).thenReturn(Optional.of(disputed));
        assertThrows(IllegalStateException.class,
                () -> service.applyPayoutWebhookByReference("REF-HOLD", "payout.successful", "evt-1", null));

        // Monotonic guard preserves successful status when late pending webhook arrives
        when(payoutRepository.findByGatewayReferenceForUpdate("REF-1")).thenReturn(Optional.of(existing));
        service.applyPayoutWebhookByReference("REF-1", "payout.pending", "evt-late", "delayed");
        assertEquals("successful", existing.getStatus());

        // Pending payout transitions to delayed and updates linked earnings (except refunded/held)
        InstructorPayout pending = payout(3, "REF-PEND", "pending", "400", List.of(10, 11), LocalDateTime.now());
        InstructorEarning eNormal = earning(10, "processing", "success", "400");
        InstructorEarning eRefunded = earning(11, "refunded", "refunded", "200");
        when(payoutRepository.findByGatewayReferenceForUpdate("REF-PEND")).thenReturn(Optional.of(pending));
        when(earningRepository.findAllById(List.of(10, 11))).thenReturn(List.of(eNormal, eRefunded));
        service.applyPayoutWebhookByReference("REF-PEND", "payout.delayed", "evt-2", "Bank holiday");
        assertEquals("delayed", pending.getStatus());
        assertEquals("Bank holiday", pending.getStatusReason());
        assertEquals("delayed", eNormal.getPayoutStatus());
        assertEquals("refunded", eRefunded.getPayoutStatus());

        // syncPayoutWebhookForEarning creates synthetic payout when none exists
        Payment p = new Payment();
        p.setOrderId("ORD-20");
        p.setCurrency("INR");
        InstructorEarning e20 = earning(20, "unpaid", "success", "600");
        when(earningRepository.findById(20)).thenReturn(Optional.of(e20));
        when(payoutRepository.findByInstructorIdOrderByPayoutDateDesc(7)).thenReturn(List.of());
        service.syncPayoutWebhookForEarning(p, 20, null, "payout.successful", "evt-3", null);
        verify(payoutRepository, atLeastOnce()).save(argThat(saved ->
                "PAYOUT-ORD-20-E20".equals(saved.getGatewayReference()) && "successful".equals(saved.getStatus())));

        // Null guards & existing payout update branches in syncPayoutWebhookForEarning
        when(earningRepository.findById(999)).thenReturn(Optional.empty());
        service.syncPayoutWebhookForEarning(p, 999, "REF-X", "payout.successful", "evt-none", null);
        when(payoutRepository.findByGatewayReferenceForUpdate("REF-PEND")).thenReturn(Optional.of(pending));
        service.syncPayoutWebhookForEarning(p, 20, "REF-PEND", "payout.successful", "evt-4", "");
        assertEquals("successful", pending.getStatus());
        assertNull(pending.getStatusReason());
        assertNotNull(pending.getSettledAt());
        assertTrue(pending.getEarningIdList().contains(20));

        // Null payment / empty paymentEarnings guards + admin hold null guard
        service.applyDisputeState(null, true, null, "e", null);
        when(earningRepository.findByPaymentId(999)).thenReturn(List.of());
        Payment noEarnPay = new Payment();
        noEarnPay.setId(999);
        service.applyDisputeState(noEarnPay, true, null, "e", null);
        service.applyAdminHoldState(null, true, "reason");
    }

    @Test
    void historyReconciliationDisputeLostHoldReleaseAndTimeline_KillSurvivingMutants() {
        // Admin hold + release transitions
        InstructorEarning heldEarning = earning(60, "halted", "success", "900");
        InstructorEarning clearEarning = earning(61, "unpaid", "success", "100");
        InstructorPayout batch = payout(6, "REF-BATCH", "pending", "1000", List.of(60, 61), LocalDateTime.of(2026, 11, 5, 10, 0));
        when(payoutRepository.findByInstructorIdOrderByPayoutDateDesc(7)).thenReturn(List.of(batch));
        service.applyAdminHoldState(heldEarning, true, "  KYC check  ");
        assertEquals("held", batch.getStatus());
        assertEquals("pending", batch.getPreHoldStatus());
        assertEquals("KYC check", batch.getDisputeReason());

        // Release blocked while earning still halted
        when(earningRepository.findAllById(List.of(60, 61))).thenReturn(List.of(heldEarning, clearEarning));
        service.applyAdminHoldState(heldEarning, false, "Try early");
        assertEquals("held", batch.getStatus());

        // Release succeeds once clear
        heldEarning.setPayoutStatus("processing");
        service.applyAdminHoldState(heldEarning, false, "KYC cleared");
        assertEquals("pending", batch.getStatus());
        assertFalse(Boolean.TRUE.equals(batch.getDisputeActive()));
        assertEquals("Hold released: KYC cleared", batch.getStatusReason());

        // Dispute won vs lost (prior successful vs prior failed)
        Payment pay6 = new Payment();
        pay6.setId(600);
        pay6.setOrderId("ORD-600");
        heldEarning.setPayment(pay6);
        when(earningRepository.findByPaymentId(600)).thenReturn(List.of(heldEarning));
        batch.setDisputeActive(true);
        batch.setStatus("held");
        batch.setPreHoldStatus("successful");
        service.applyDisputeState(pay6, false, "won", "evt-w", null);
        assertEquals("successful", batch.getStatus());
        batch.setDisputeActive(true);
        batch.setStatus("held");
        batch.setPreHoldStatus("pending");
        service.applyDisputeState(pay6, false, "lost", "evt-l", null);
        assertEquals("failed", batch.getStatus());

        // 3-source reconciliation + filters + summary + timeline detail
        Course c = new Course(instructor, "Distributed Systems", "Desc", (com.olp.entity.CourseStatus) null);
        c.setId(50);
        heldEarning.setCourse(c);
        clearEarning.setCourse(c);
        clearEarning.setPayoutStatus("paid");
        InstructorEarning delayedStandalone = earning(62, "delayed", "success", "250");
        delayedStandalone.setCourse(c);
        delayedStandalone.setCreatedAt(LocalDateTime.of(2026, 11, 8, 9, 0));
        Payment p62 = new Payment();
        p62.setOrderId("ORD-62");
        delayedStandalone.setPayment(p62);

        when(earningRepository.findByInstructorIdOrderByCreatedAtDesc(7))
                .thenReturn(List.of(heldEarning, clearEarning, delayedStandalone));
        when(payoutRepository.findByInstructorIdOrderByPayoutDateDesc(7)).thenReturn(List.of(batch));
        when(paymentAuditService.list("payout.hold")).thenReturn(List.of());
        when(paymentAuditService.list("payout.settled")).thenReturn(List.of(
                Map.of("instructorId", 7, "reference", "LEGACY-1", "amount", "300", "status", "settled",
                        "recordedAt", "2026-11-06T12:00:00", "earningIds", List.of(61)),
                Map.of("instructorId", 7, "reference", "REF-BATCH", "amount", "1000") // deduplicated
        ));

        com.olp.dto.PayoutHistoryResponse hist = service.getPayoutHistory(
                instructor, null, "ALL", "2026-11-01", "2026-11-30", "Distributed", 0, 10);
        assertEquals(3L, hist.getTotalElements());
        assertEquals(1, hist.getSummary().getSuccessfulCount());
        assertEquals(1, hist.getSummary().getFailedCount());
        assertEquals(1, hist.getSummary().getDelayedCount());

        com.olp.dto.PayoutStatusSummaryDto summaryOnly = service.getPayoutStatusSummary(instructor, 7);
        assertEquals(3L, summaryOnly.getTotalPayoutsCount());

        // Timeline matching via reference, earningId, orderId + chargeback outcomes
        com.olp.entity.WebhookEvent e1 = new com.olp.entity.WebhookEvent();
        e1.setEventId("w1");
        e1.setEventType("payout.pending");
        e1.setPayload("{\"reference\":\"REF-BATCH\"}");
        e1.setProcessedAt(LocalDateTime.of(2026, 11, 5, 10, 0));
        com.olp.entity.WebhookEvent e2 = new com.olp.entity.WebhookEvent();
        e2.setEventId("w2");
        e2.setEventType("chargeback.resolved");
        e2.setPayload("{\"orderId\":\"ORD-600\",\"outcome\":\"won\"}");
        e2.setProcessedAt(LocalDateTime.of(2026, 11, 6, 10, 0));
        when(earningRepository.findAllById(any())).thenReturn(List.of(heldEarning, clearEarning));
        when(webhookEventRepository.findByEventTypeInOrderByProcessedAtDesc(anyList())).thenReturn(List.of(e2, e1));

        com.olp.dto.PayoutDetailResponse detail = service.getPayoutDetail(instructor, "REF-BATCH");
        assertEquals(2, detail.getTimeline().size());
        assertEquals("pending", detail.getTimeline().get(0).getMappedStatus());
        assertEquals("successful", detail.getTimeline().get(1).getMappedStatus());

        // Validation guards
        assertThrows(IllegalArgumentException.class,
                () -> service.getPayoutHistory(instructor, null, "BOGUS", null, null, null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> service.getPayoutHistory(instructor, null, "ALL", "2026-11-10", "2026-11-01", null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> service.getPayoutDetail(instructor, " "));
        when(payoutRepository.findByGatewayReference("OTHER-REF")).thenReturn(Optional.of(batch));
        assertThrows(AccessDeniedException.class, () -> service.getPayoutDetail(instructor, "OTHER-REF"));
        assertThrows(com.olp.exception.ResourceNotFoundException.class,
                () -> service.getPayoutDetail(admin, "NON-EXISTENT"));
    }

    @Test
    void disputeAndAdminHoldStates_holdAndRestorePriorStatusesCleanly() {
        Payment disputedPayment = new Payment();
        disputedPayment.setId(500);
        disputedPayment.setOrderId("ORD-500");
        disputedPayment.setStatus("disputed");

        InstructorEarning e = earning(50, "paid", "disputed", "700");
        e.setPayment(disputedPayment);
        InstructorPayout p = payout(5, "REF-5", "successful", "700", List.of(50), LocalDateTime.now());

        when(earningRepository.findByPaymentId(500)).thenReturn(List.of(e));
        when(payoutRepository.findByInstructorIdOrderByPayoutDateDesc(7)).thenReturn(List.of(p));

        service.applyDisputeState(disputedPayment, true, null, "evt-disp-1", "  Chargeback filed  ");
        assertEquals("held", p.getStatus());
        assertEquals("successful", p.getPreHoldStatus());
        assertTrue(p.getDisputeActive());
        assertEquals("Chargeback filed", p.getDisputeReason());

        // Resolve won after underlying earning cleared restores preHoldStatus ("successful")
        e.setPayoutStatus("paid");
        disputedPayment.setStatus("success");
        when(earningRepository.findAllById(List.of(50))).thenReturn(List.of(e));
        service.applyDisputeState(disputedPayment, false, "won", "evt-disp-2", null);
        assertFalse(p.getDisputeActive());
        assertEquals("successful", p.getStatus());
        assertNull(p.getPreHoldStatus());

        // Admin hold & release
        service.applyAdminHoldState(e, true, "Audit review");
        assertEquals("held", p.getStatus());
        assertEquals("Audit review", p.getDisputeReason());

        service.applyAdminHoldState(e, false, "Audit passed");
        assertFalse(p.getDisputeActive());
        assertEquals("successful", p.getStatus());
        assertEquals("Hold released: Audit passed", p.getStatusReason());
    }

    @Test
    void getPayoutHistorySummaryAndDetail_reconcileThreeSourcesFilterPaginateAndBuildTimeline() {
        assertThrows(AccessDeniedException.class,
                () -> service.getPayoutHistory(student, null, "ALL", null, null, null, 0, 20));
        assertThrows(IllegalArgumentException.class,
                () -> service.getPayoutHistory(instructor, null, "ALL", null, null, null, -1, 20));
        assertThrows(IllegalArgumentException.class,
                () -> service.getPayoutHistory(instructor, null, "INVALID", null, null, null, 0, 20));
        assertThrows(IllegalArgumentException.class,
                () -> service.getPayoutHistory(instructor, null, "ALL", "2026-11-20", "2026-11-01", null, 0, 20));
        assertThrows(AccessDeniedException.class,
                () -> service.getPayoutHistory(instructor, 99, "ALL", null, null, null, 0, 20));

        // 1) Persisted payout record (successful)
        InstructorEarning e1 = earning(1, "paid", "success", "500.00");
        InstructorPayout rec1 = payout(101, "REF-101", "successful", "500.00", List.of(1),
                LocalDateTime.of(2026, 11, 15, 10, 0));
        // 2) Legacy audit settled row (failed, deduplicated ref)
        Map<String, Object> legacyRow = Map.of(
                "instructorId", 7,
                "reference", "REF-LEG-2",
                "amount", "300.00",
                "status", "failed",
                "bankName", "SBI",
                "recordedAt", "2026-11-12T09:00:00"
        );
        // 3) Earning-level trackable row (halted -> overlay makes it held with admin hold reason)
        InstructorEarning eHeld = earning(3, "halted", "success", "250.00");
        eHeld.setCreatedAt(LocalDateTime.of(2026, 11, 14, 8, 0));

        when(earningRepository.findByInstructorIdOrderByCreatedAtDesc(7)).thenReturn(List.of(e1, eHeld));
        when(payoutRepository.findByInstructorIdOrderByPayoutDateDesc(7)).thenReturn(List.of(rec1));
        when(paymentAuditService.list("payout.settled")).thenReturn(List.of(legacyRow));
        when(paymentAuditService.list("payout.hold")).thenReturn(List.of(
                Map.of("earningId", 3, "reason", "Compliance hold reason")
        ));

        InstructorEarningRepository.EarningsTotals totals = mock(InstructorEarningRepository.EarningsTotals.class);
        when(totals.getUnpaid()).thenReturn(new BigDecimal("150.00"));
        when(earningRepository.summarize(7)).thenReturn(totals);

        PayoutHistoryResponse full = service.getPayoutHistory(
                instructor, null, "ALL", "2026-11-01", "2026-11-30", null, 0, 10);
        assertEquals(3L, full.getTotalElements());
        assertEquals(3L, full.getSummary().getTotalPayoutsCount());
        assertEquals(1L, full.getSummary().getSuccessfulCount());
        assertEquals(1L, full.getSummary().getFailedCount());
        assertEquals(1L, full.getSummary().getHeldCount());
        assertEquals(new BigDecimal("500.00"), full.getSummary().getSuccessfulAmount());
        assertEquals(new BigDecimal("250.00"), full.getSummary().getHeldAmount());
        assertEquals(new BigDecimal("150.00"), full.getSummary().getAvailableUnpaidBalance());

        // Search filter + status summary
        PayoutHistoryResponse searchFiltered = service.getPayoutHistory(
                instructor, null, "ALL", null, null, "Compliance", 0, 10);
        assertEquals(1L, searchFiltered.getTotalElements());
        assertEquals("held", searchFiltered.getPayouts().get(0).getStatus());

        PayoutStatusSummaryDto summary = service.getPayoutStatusSummary(instructor, null);
        assertEquals(3L, summary.getTotalPayoutsCount());

        // Detail & Timeline for REF-101
        when(earningRepository.findAllById(any())).thenReturn(List.of(e1));
        WebhookEvent ev1 = new WebhookEvent("REF-101", "payout.settled", "{\"reference\":\"REF-101\"}");
        ev1.setProcessedAt(LocalDateTime.of(2026, 11, 15, 9, 55));
        WebhookEvent ev2 = new WebhookEvent("evt-cb", "chargeback.resolved", "{\"orderId\":\"ORD-1\",\"outcome\":\"won\"}");
        ev2.setProcessedAt(LocalDateTime.of(2026, 11, 15, 10, 5));
        when(webhookEventRepository.findByEventTypeInOrderByProcessedAtDesc(any())).thenReturn(List.of(ev2, ev1));

        PayoutDetailResponse detail = service.getPayoutDetail(instructor, "REF-101");
        assertEquals("REF-101", detail.getPayout().getGatewayReference());
        assertEquals(2, detail.getTimeline().size());
        assertEquals("successful", detail.getTimeline().get(1).getMappedStatus());

        // Non-owner detail check returns 403 when owned by someone else, 404 when non-existent
        when(payoutRepository.findByGatewayReference("OTHER-REF")).thenReturn(Optional.of(rec1));
        assertThrows(AccessDeniedException.class, () -> service.getPayoutDetail(instructor, "OTHER-REF"));
        when(payoutRepository.findByGatewayReference("NONE-REF")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getPayoutDetail(instructor, "NONE-REF"));
    }
}
