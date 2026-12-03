package com.olp.service;

import com.olp.dto.BankPayoutRequest;
import com.olp.dto.InstructorEarningsResponse;
import com.olp.entity.Course;
import com.olp.entity.CourseStatus;
import com.olp.entity.InstructorEarning;
import com.olp.entity.InstructorPayoutAccount;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.InstructorEarningRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InstructorPayoutServiceTest {

    @Mock private InstructorEarningRepository earningRepository;
    @Mock private PaymentAuditService audit;
    @Mock private BankAccountService accounts;
    @Mock private FinancialGovernanceService governance;
    @Mock private PaymentGateway gateway;
    @Mock private RoyaltyRefundService royalties;
    @Mock private InstructorPayoutHistoryService payoutHistoryService;
    @Mock private InstructorPayoutAccountService payoutAccountService;
    @Mock private EntityManager entityManager;

    private InstructorPayoutService service;
    private InstructorPayoutService payoutService;
    private User instructor;
    private User admin;
    private User student;
    private Course course;
    private Payment payment;

    @BeforeEach
    void setUp() {
        payoutService = new InstructorPayoutService(earningRepository);
        service = new InstructorPayoutService(earningRepository);
        ReflectionTestUtils.setField(service, "audit", audit);
        ReflectionTestUtils.setField(service, "accounts", accounts);
        ReflectionTestUtils.setField(service, "governance", governance);
        ReflectionTestUtils.setField(service, "gateway", gateway);
        ReflectionTestUtils.setField(service, "royalties", royalties);
        ReflectionTestUtils.setField(service, "payoutHistoryService", payoutHistoryService);
        ReflectionTestUtils.setField(service, "payoutAccountService", payoutAccountService);
        ReflectionTestUtils.setField(service, "entityManager", entityManager);

        instructor = new User("Dr. Knuth", "knuth@olp.test", "hash", "instructor");
        instructor.setId(7);
        admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(1);
        student = new User("Student", "s@olp.test", "hash", "student");
        student.setId(20);
        course = new Course(instructor, "Algorithms", "Desc", (com.olp.entity.CourseStatus) null);
        course.setId(33);

        User mainInst = new User("Dr. Sarah Chen", "sarah@instructor.com", "hash", "instructor", "active");
        mainInst.setId(201);
        Course mainCourse = new Course(mainInst, "Cloud Microservices", "Spring Cloud", CourseStatus.PUBLISHED);
        mainCourse.setId(5);
        payment = new Payment("OLP-EARN-1", student, mainCourse, new BigDecimal("1000.00"), "INR");
        payment.setId(1);
        payment.setStatus("success");
    }

    private InstructorEarning earning(Integer id, String paymentStatus, String refundStatus, String payoutStatus,
                                      BigDecimal gross, BigDecimal commission, BigDecimal net) {
        Payment p = new Payment();
        p.setId(id + 100);
        p.setOrderId("ORD-" + id);
        p.setAmount(gross);
        p.setStatus(paymentStatus);
        p.setRefundStatus(refundStatus);
        InstructorEarning e = new InstructorEarning(instructor, course, p, gross, commission, net);
        e.setId(id);
        e.setPayoutStatus(payoutStatus);
        e.setCreatedAt(LocalDateTime.now());
        return e;
    }

    @Test
    void getEarningsReportAndAdminViews_aggregateTotalsAndEnforceRoles() {
        assertThrows(AccessDeniedException.class, () -> service.getEarningsReport(null));
        assertThrows(AccessDeniedException.class, () -> service.getEarningsReport(student));
        assertThrows(AccessDeniedException.class, () -> service.getAllEarningsForAdmin(instructor));

        InstructorEarning eUnpaid = earning(1, "success", "none", "unpaid",
                new BigDecimal("1000.00"), new BigDecimal("200.00"), new BigDecimal("800.00"));
        InstructorEarning ePaid = earning(2, "success", "none", "paid",
                new BigDecimal("500.00"), new BigDecimal("100.00"), new BigDecimal("400.00"));
        InstructorEarning eRefunded = earning(3, "success", "refunded", "unpaid",
                new BigDecimal("300.00"), new BigDecimal("60.00"), new BigDecimal("240.00"));

        when(earningRepository.findByInstructorIdOrderByCreatedAtDesc(7))
                .thenReturn(List.of(eUnpaid, ePaid, eRefunded));

        InstructorEarningsResponse report = service.getEarningsReport(instructor);
        assertEquals(new BigDecimal("1800.00"), report.getLifetimeGrossRevenue());
        assertEquals(new BigDecimal("360.00"), report.getPlatformCommissionDeducted());
        assertEquals(new BigDecimal("1440.00"), report.getNetTakeHomeEarnings());
        assertEquals(new BigDecimal("800.00"), report.getUnpaidBalance());
        assertEquals(3, report.getSales().size());

        when(earningRepository.findAll()).thenReturn(List.of(eUnpaid, ePaid));
        assertEquals(2, service.getEarningsReport(admin).getSales().size());
        assertEquals(2, service.getAllEarningsForAdmin(admin).size());
    }

    @Test
    void settleHaltAndUnhalt_enforceAdminLockingAndStateTransitions() {
        InstructorEarning paid = earning(1, "success", "none", "paid",
                new BigDecimal("500"), new BigDecimal("100"), new BigDecimal("400"));
        InstructorEarning unpaid = earning(2, "success", "none", "unpaid",
                new BigDecimal("1000"), new BigDecimal("200"), new BigDecimal("800"));
        InstructorEarning failedPay = earning(3, "failed", "none", "unpaid",
                new BigDecimal("500"), new BigDecimal("100"), new BigDecimal("400"));

        assertThrows(AccessDeniedException.class, () -> service.settleEarningPayout(instructor, 1));
        assertThrows(AccessDeniedException.class, () -> service.haltEarningPayout(instructor, 2, "Dispute"));
        assertThrows(AccessDeniedException.class, () -> service.unhaltEarningPayout(instructor, 2, "Clear"));

        when(earningRepository.findById(99)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.settleEarningPayout(admin, 99));

        // Already paid short-circuits cleanly
        when(earningRepository.findById(1)).thenReturn(Optional.of(paid));
        service.settleEarningPayout(admin, 1);
        verify(earningRepository, never()).save(paid);

        // Failed payment cannot be settled or halted
        when(earningRepository.findById(3)).thenReturn(Optional.of(failedPay));
        assertThrows(IllegalStateException.class, () -> service.settleEarningPayout(admin, 3));
        assertThrows(IllegalStateException.class, () -> service.haltEarningPayout(admin, 3, "Valid reason"));

        // Halt transitions unpaid -> halted and notifies audit + history service
        when(earningRepository.findById(2)).thenReturn(Optional.of(unpaid));
        service.haltEarningPayout(admin, 2, "Chargeback investigation");
        assertEquals("halted", unpaid.getPayoutStatus());
        verify(entityManager).find(Payment.class, 102, LockModeType.PESSIMISTIC_WRITE);
        verify(entityManager).refresh(unpaid);
        verify(audit).record(startsWith("hold-"), eq("payout.hold"), any());
        verify(earningRepository).save(unpaid);
        verify(payoutHistoryService).applyAdminHoldState(unpaid, true, "Chargeback investigation");

        // Release transitions halted -> unpaid
        service.unhaltEarningPayout(admin, 2);
        assertEquals("unpaid", unpaid.getPayoutStatus());
        verify(audit).record(startsWith("release-"), eq("payout.release"), any());
        verify(payoutHistoryService).applyAdminHoldState(eq(unpaid), eq(false), any());

        // Releasing non-halted fails
        assertThrows(IllegalStateException.class, () -> service.unhaltEarningPayout(admin, 2, "Already released"));

        // Admin direct settle fallback when gateway/accounts null
        ReflectionTestUtils.setField(service, "accounts", null);
        ReflectionTestUtils.setField(service, "gateway", null);
        service.settleEarningPayout(admin, 2);
        assertEquals("paid", unpaid.getPayoutStatus());
    }

    @Test
    void withdrawAndSavedAccount_settleViaVerifiedAccountDeductDebtAndWithholdTax() {
        assertThrows(IllegalArgumentException.class, () -> service.withdrawAllEarningsForInstructor(instructor));
        assertThrows(AccessDeniedException.class, () -> service.withdrawAllEarningsForInstructor(student,
                new BankPayoutRequest("123456789", "HDFC0001234", "HDFC")));
        assertThrows(AccessDeniedException.class, () -> service.withdrawSavedAccount(student));

        InstructorEarning unpaid = earning(10, "success", "none", "unpaid",
                new BigDecimal("1000.00"), new BigDecimal("200.00"), new BigDecimal("800.00"));
        when(earningRepository.findByInstructorIdOrderByCreatedAtDesc(7)).thenReturn(List.of(unpaid));

        InstructorPayoutAccount verified = new InstructorPayoutAccount();
        verified.setGatewayAccountToken("tok_inst_7");
        verified.setMaskedAccount("•••• 6789");
        verified.setBankName("HDFC Bank");
        verified.setIfscCode("HDFC0001234");
        when(payoutAccountService.findAndEnforceVerifiedAccountForPayout(instructor)).thenReturn(Optional.of(verified));

        // Mismatched ad-hoc bank destination vs verified saved account throws
        assertThrows(IllegalArgumentException.class, () -> service.withdrawAllEarningsForInstructor(
                instructor, new BankPayoutRequest("987654321", "HDFC0001234", "HDFC Bank")));

        when(royalties.debt(7)).thenReturn(new BigDecimal("100.00"));
        when(governance.withholdingRate()).thenReturn(new BigDecimal("0.10"));
        // (800 - 100) * 0.10 = 70.00 withheld -> net 630.00
        when(gateway.transferPayout("tok_inst_7", new BigDecimal("630.00"), "INR", "payout-7-[10]"))
                .thenReturn("UTR-7001");

        Map<String, Object> result = service.withdrawSavedAccount(instructor);
        assertEquals(true, result.get("success"));
        assertEquals(new BigDecimal("630.00"), result.get("amountWithdrawn"));
        assertEquals(new BigDecimal("70.00"), result.get("withholdingAmount"));
        assertEquals("UTR-7001", result.get("utrNumber"));
        assertEquals("paid", unpaid.getPayoutStatus());
        verify(payoutHistoryService).recordSettledPayout(
                eq(instructor), eq("UTR-7001"), eq(new BigDecimal("630.00")),
                eq(new BigDecimal("800.00")), eq(new BigDecimal("70.00")), eq(new BigDecimal("100.00")),
                eq("HDFC Bank"), eq("HDFC0001234"), eq("•••• 6789"), eq(List.of(10)));
        verify(royalties).recovered(7, "UTR-7001", new BigDecimal("100.00"));
        verify(audit).record(eq("UTR-7001"), eq("payout.settled"), any());
    }

    @Test
    void payoutHistoryEarningsPageAndQuote_validateRolesBoundsAndMath() {
        assertThrows(AccessDeniedException.class, () -> service.payoutHistory(student));
        assertThrows(AccessDeniedException.class, () -> service.earningsPage(student, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> service.earningsPage(instructor, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> service.earningsPage(instructor, 0, 201));
        assertThrows(AccessDeniedException.class, () -> service.payoutQuote(admin));

        when(audit.list("payout.settled")).thenReturn(List.of(
                Map.of("instructorId", 7, "amount", 500),
                Map.of("instructorId", 99, "amount", 900)
        ));
        assertEquals(1, service.payoutHistory(instructor).size());
        assertEquals(2, service.payoutHistory(admin).size());

        InstructorEarningRepository.EarningsTotals totals = mock(InstructorEarningRepository.EarningsTotals.class);
        when(totals.getGross()).thenReturn(new BigDecimal("1000.00"));
        when(totals.getCommission()).thenReturn(new BigDecimal("200.00"));
        when(totals.getNet()).thenReturn(new BigDecimal("800.00"));
        when(totals.getUnpaid()).thenReturn(new BigDecimal("500.00"));
        when(earningRepository.summarize(7)).thenReturn(totals);
        when(earningRepository.findLedger(7, PageRequest.of(0, 10))).thenReturn(new PageImpl<>(List.of()));

        Map<String, Object> page = service.earningsPage(instructor, 0, 10);
        assertEquals(0L, page.get("totalElements"));
        InstructorEarningsResponse summary = (InstructorEarningsResponse) page.get("summary");
        assertEquals(new BigDecimal("500.00"), summary.getUnpaidBalance());

        when(royalties.debt(7)).thenReturn(new BigDecimal("200.00"));
        when(governance.withholdingRate()).thenReturn(new BigDecimal("0.10"));
        Map<String, Object> quote = service.payoutQuote(instructor);
        assertEquals(new BigDecimal("500.00"), quote.get("grossRoyalty"));
        assertEquals(new BigDecimal("200.00"), quote.get("refundDebtRecovered"));
        assertEquals(new BigDecimal("30.00"), quote.get("withholdingAmount"));
        assertEquals(new BigDecimal("270.00"), quote.get("netPayout"));
    }

    @Test
    @DisplayName("US-PG07 & US-PG08: getEarningsReport computes lifetime gross, platform fee, and net royalties")
    void testGetEarningsReport_Success_AggregatesRoyalties() {
        User mainInst = payment.getCourse().getInstructor();
        // Earning 1: ₹1000 gross -> Platform ₹200, Net ₹800, unpaid
        InstructorEarning e1 = new InstructorEarning(
                mainInst, payment.getCourse(), payment,
                new BigDecimal("1000.00"), new BigDecimal("200.00"), new BigDecimal("800.00")
        );
        e1.setId(1);
        e1.setPayoutStatus("unpaid");
        e1.setCreatedAt(LocalDateTime.now());

        // Earning 2: ₹500 gross -> Platform ₹100, Net ₹400, paid
        InstructorEarning e2 = new InstructorEarning(
                mainInst, payment.getCourse(), payment,
                new BigDecimal("500.00"), new BigDecimal("100.00"), new BigDecimal("400.00")
        );
        e2.setId(2);
        e2.setPayoutStatus("paid");
        e2.setCreatedAt(LocalDateTime.now());

        when(earningRepository.findByInstructorIdOrderByCreatedAtDesc(201)).thenReturn(List.of(e1, e2));

        InstructorEarningsResponse report = payoutService.getEarningsReport(mainInst);

        assertNotNull(report);
        assertEquals(201, report.getInstructorId());
        assertEquals("Dr. Sarah Chen", report.getInstructorName());
        assertEquals(new BigDecimal("1500.00"), report.getLifetimeGrossRevenue());
        assertEquals(new BigDecimal("300.00"), report.getPlatformCommissionDeducted());
        assertEquals(new BigDecimal("1200.00"), report.getNetTakeHomeEarnings());
        assertEquals(new BigDecimal("800.00"), report.getUnpaidBalance()); // only e1 is unpaid
        assertEquals(2, report.getSales().size());
    }

    @Test
    @DisplayName("US-PG07: Non-instructor student querying earnings report receives AccessDeniedException")
    void testGetEarningsReport_Student_ThrowsAccessDeniedException() {
        assertThrows(AccessDeniedException.class, () -> payoutService.getEarningsReport(student));
        verify(earningRepository, never()).findByInstructorIdOrderByCreatedAtDesc(any());
    }

    @Test
    @DisplayName("US-PG08 & FR-A26: Admin settles instructor payout status to paid")
    void testSettleEarningPayout_Admin_Success() {
        User mainInst = payment.getCourse().getInstructor();
        InstructorEarning earning = new InstructorEarning(
                mainInst, payment.getCourse(), payment,
                new BigDecimal("1000.00"), new BigDecimal("200.00"), new BigDecimal("800.00")
        );
        earning.setId(10);
        earning.setPayoutStatus("unpaid");

        when(earningRepository.findById(10)).thenReturn(Optional.of(earning));

        payoutService.settleEarningPayout(admin, 10);

        assertEquals("paid", earning.getPayoutStatus());
        verify(earningRepository).save(earning);
    }

    @Test
    @DisplayName("US-PG08: Non-admin attempting to settle payout throws AccessDeniedException")
    void testSettleEarningPayout_NonAdmin_ThrowsAccessDeniedException() {
        assertThrows(AccessDeniedException.class, () -> payoutService.settleEarningPayout(instructor, 10));
        verify(earningRepository, never()).save(any());
    }

    @Test
    @DisplayName("US-PG08: Settling non-existent earning record throws ResourceNotFoundException")
    void testSettleEarningPayout_NotFound_ThrowsException() {
        when(earningRepository.findById(999)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> payoutService.settleEarningPayout(admin, 999));
    }
    @Test
    void refundedAndPendingSalesAreExcludedFromUnpaidBalance() {
        User mainInst = payment.getCourse().getInstructor();
        InstructorEarning earning = new InstructorEarning(mainInst, payment.getCourse(), payment,
                new BigDecimal("200.00"), new BigDecimal("40.00"), new BigDecimal("160.00"));
        earning.setPayoutStatus("unpaid");
        when(earningRepository.findByInstructorIdOrderByCreatedAtDesc(201)).thenReturn(List.of(earning));
        for (String status : List.of("refunded", "pending")) {
            payment.setRefundStatus(status);
            assertEquals(0, payoutService.getEarningsReport(mainInst).getUnpaidBalance().signum());
        }
        payment.setRefundStatus("failed");
        assertEquals(new BigDecimal("160.00"), payoutService.getEarningsReport(mainInst).getUnpaidBalance());
    }
}
