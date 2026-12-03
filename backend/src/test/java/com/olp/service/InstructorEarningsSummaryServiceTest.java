package com.olp.service;

import com.olp.dto.EarningsSummaryResponse;
import com.olp.entity.Course;
import com.olp.entity.CourseInstructor;
import com.olp.entity.InstructorEarning;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.InstructorEarningRepository;
import com.olp.repository.PaymentRepository;
import com.olp.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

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
class InstructorEarningsSummaryServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private InstructorEarningRepository instructorEarningRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private CourseInstructorRepository courseInstructorRepository;
    @Mock private PaymentPolicyService paymentPolicyService;
    @Mock private FinancialGovernanceService financialGovernanceService;
    @Mock private RoyaltyRefundService royaltyRefundService;
    @Mock private UserRepository userRepository;

    private InstructorEarningsSummaryService service;
    private User instructor;
    private User pendingInstructor;
    private User admin;
    private User student;
    private Course course1;
    private Course course2;

    @BeforeEach
    void setUp() {
        service = new InstructorEarningsSummaryService(
                paymentRepository, instructorEarningRepository, courseRepository, courseInstructorRepository,
                paymentPolicyService, financialGovernanceService, royaltyRefundService, userRepository
        );
        instructor = new User("Ada", "ada@olp.test", "hash", "instructor", "active");
        instructor.setId(7);
        pendingInstructor = new User("Pending", "p@olp.test", "hash", "instructor", "pending");
        pendingInstructor.setId(8);
        admin = new User("Admin", "admin@olp.test", "hash", "admin", "active");
        admin.setId(1);
        student = new User("Student", "s@olp.test", "hash", "student", "active");
        student.setId(20);

        course1 = new Course(instructor, "Algorithms", "Desc", (com.olp.entity.CourseStatus) null);
        course1.setId(10);
        course2 = new Course(instructor, "Compilers", "Desc", (com.olp.entity.CourseStatus) null);
        course2.setId(11);
    }

    @Test
    void resolveUser_andRoleAndPeriodValidation_enforceSecurityAndInputRules() {
        assertThrows(InvalidCredentialsException.class, () -> service.resolveUser(null));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken(instructor, null, List.of())));
        when(userRepository.findByEmail("ada@olp.test")).thenReturn(Optional.of(instructor));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken("ada@olp.test", null, List.of())));

        assertThrows(InvalidCredentialsException.class,
                () -> service.getEarningsSummary(null, null, "ALL", null, null, null));
        assertThrows(AccessDeniedException.class,
                () -> service.getEarningsSummary(student, null, "ALL", null, null, null));
        assertThrows(AccessDeniedException.class,
                () -> service.getEarningsSummary(pendingInstructor, null, "ALL", null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.getEarningsSummary(instructor, null, "INVALID_PERIOD", null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.getEarningsSummary(instructor, null, "ALL", "2026-11-20", "2026-11-01", null));
        assertThrows(IllegalArgumentException.class,
                () -> service.getEarningsSummary(instructor, null, "ALL", "bad-date", null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.getEarningsSummary(instructor, null, "ALL", null, null, "HOUR"));

        when(courseRepository.findById(999)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> service.getEarningsSummary(instructor, 999, "ALL", null, null, null));

        Course otherCourse = new Course(pendingInstructor, "Other", "Desc", (com.olp.entity.CourseStatus) null);
        otherCourse.setId(99);
        when(courseRepository.findById(99)).thenReturn(Optional.of(otherCourse));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(99, 7)).thenReturn(false);
        assertThrows(AccessDeniedException.class,
                () -> service.getEarningsSummary(instructor, 99, "ALL", null, null, null));
    }

    @Test
    void getEarningsSummary_computesSalesRefundsCommissionsTaxesAndBreakdownsAcrossPeriods() {
        when(courseRepository.findByInstructorIdOrderByIdAsc(7)).thenReturn(List.of(course1));
        CourseInstructor coTaught = new CourseInstructor();
        coTaught.setCourse(course2);
        when(courseInstructorRepository.findByInstructorId(7)).thenReturn(List.of(coTaught));

        Payment p1 = new Payment();
        p1.setId(100);
        p1.setOrderId("ORD-1");
        p1.setCourse(course1);
        p1.setStudent(student);
        p1.setAmount(new BigDecimal("1000.00"));
        p1.setWalletAmountUsed(BigDecimal.ZERO);
        p1.setPlatformFee(new BigDecimal("200.00"));
        p1.setRefundStatus("none");
        p1.setCreatedAt(LocalDateTime.of(2026, 11, 10, 14, 0));

        Payment p2 = new Payment();
        p2.setId(101);
        p2.setOrderId("ORD-2");
        p2.setCourse(course2);
        p2.setStudent(student);
        p2.setAmount(new BigDecimal("300.00"));
        p2.setWalletAmountUsed(new BigDecimal("200.00"));
        p2.setPlatformFee(BigDecimal.ZERO);
        p2.setRefundStatus("refunded");
        p2.setRefundAmount(new BigDecimal("250.00"));
        p2.setCreatedAt(LocalDateTime.of(2026, 11, 12, 10, 0));

        Payment p3PendingRefund = new Payment();
        p3PendingRefund.setId(102);
        p3PendingRefund.setOrderId("ORD-3");
        p3PendingRefund.setCourse(course1);
        p3PendingRefund.setStudent(student);
        p3PendingRefund.setAmount(new BigDecimal("500.00"));
        p3PendingRefund.setPlatformFee(new BigDecimal("100.00"));
        p3PendingRefund.setRefundStatus("pending");
        p3PendingRefund.setRefundAmount(new BigDecimal("500.00"));
        p3PendingRefund.setCreatedAt(LocalDateTime.of(2026, 11, 14, 9, 0));

        when(paymentRepository.findConfirmedPaymentsForEarnings(any(), any(), any()))
                .thenReturn(List.of(p1, p2, p3PendingRefund));

        InstructorEarning ie1 = new InstructorEarning();
        ie1.setPayment(p1);
        ie1.setPayoutStatus("paid");
        InstructorEarning ie2 = new InstructorEarning();
        ie2.setPayment(p2);
        ie2.setPayoutStatus("halted");
        when(instructorEarningRepository.findByInstructorIdOrderByCreatedAtDesc(7)).thenReturn(List.of(ie1, ie2));

        when(financialGovernanceService.withholdingRate()).thenReturn(new BigDecimal("0.10"));
        when(financialGovernanceService.commissionTaxRate()).thenReturn(new BigDecimal("0.18"));
        when(paymentPolicyService.forOrder(any())).thenReturn(Map.of("commissionRate", "0.20", "taxRate", "0.18"));
        when(royaltyRefundService.debt(7)).thenReturn(new BigDecimal("45.00"));

        EarningsSummaryResponse resp = service.getEarningsSummary(
                instructor, null, "ALL", "2026-11-01", "2026-11-30", "WEEK");

        assertEquals(7, resp.getInstructorId());
        assertEquals("CUSTOM", resp.getPeriod());
        assertEquals("WEEK", resp.getGroupBy());
        assertEquals(new BigDecimal("2000.00"), resp.getTotalSales());
        assertEquals(new BigDecimal("250.00"), resp.getTotalRefunds());
        assertEquals(new BigDecimal("500.00"), resp.getPendingRefunds());
        assertEquals(3L, resp.getConfirmedTransactionsCount());
        assertEquals(1L, resp.getRefundedTransactionsCount());
        assertEquals(2, resp.getCoursesWithSalesCount());
        assertEquals(new BigDecimal("45.00"), resp.getOutstandingRefundDebt());
        assertTrue(resp.getPaidOutAmount().signum() > 0);
        assertTrue(resp.getHaltedAmount().signum() > 0);
        assertTrue(resp.getTotalCommissionTax().signum() > 0);
        assertTrue(resp.getTotalWithholdingTax().signum() > 0);
        assertEquals(2, resp.getCourseBreakdowns().size());
        assertFalse(resp.getPeriodSeries().isEmpty());

        // Exercise preset date periods cleanly without error
        for (String p : List.of("TODAY", "7D", "30D", "90D", "MTD", "QTD", "YTD", "1Y")) {
            EarningsSummaryResponse preset = service.getEarningsSummary(instructor, null, p, null, null, null);
            assertEquals(p, preset.getPeriod());
        }
    }

    @Test
    void getEarningsTransactions_paginatesAndHandlesAdminEmptyAndInvalidPagination() {
        assertThrows(IllegalArgumentException.class,
                () -> service.getEarningsTransactions(admin, null, "ALL", null, null, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> service.getEarningsTransactions(admin, null, "ALL", null, null, 0, 201));

        // Admin with no courses returns empty paginated result
        when(courseRepository.findAll()).thenReturn(List.of());
        Map<String, Object> empty = service.getEarningsTransactions(admin, null, "ALL", null, null, 0, 10);
        assertEquals(0, empty.get("totalElements"));
        assertTrue(((List<?>) empty.get("transactions")).isEmpty());

        // Course-scoped query maps transaction DTO fields
        when(courseRepository.findById(10)).thenReturn(Optional.of(course1));
        Payment p = new Payment();
        p.setId(200);
        p.setOrderId("ORD-200");
        p.setInvoiceNumber("INV-200");
        p.setCourse(course1);
        p.setStudent(student);
        p.setPaymentMethod("UPI");
        p.setCurrency("INR");
        p.setAmount(new BigDecimal("500.00"));
        p.setPlatformFee(new BigDecimal("100.00"));
        p.setCreatedAt(LocalDateTime.now());

        when(paymentRepository.findConfirmedPaymentsForEarnings(eq(java.util.Collections.singleton(10)), any(), any()))
                .thenReturn(List.of(p));
        when(instructorEarningRepository.findByCourseIdOrderByCreatedAtDesc(10)).thenReturn(List.of());

        when(paymentPolicyService.forOrder(any())).thenReturn(Map.of("commissionRate", "0.20", "taxRate", "0.18"));
        when(financialGovernanceService.commissionTaxRate()).thenReturn(new BigDecimal("0.18"));
        when(financialGovernanceService.withholdingRate()).thenReturn(new BigDecimal("0.10"));

        Map<String, Object> page = service.getEarningsTransactions(admin, 10, "30D", null, null, 0, 10);
        assertEquals(1, page.get("totalElements"));
        assertEquals(1, page.get("totalPages"));
        assertEquals(1, ((List<?>) page.get("transactions")).size());
    }

    @Test
    void exactMathRefundStatusVariantsPayoutStatesDayMonthGroupingAndErrorPaths() {
        when(userRepository.findByEmail("missing@olp.test")).thenReturn(Optional.empty());
        assertThrows(InvalidCredentialsException.class,
                () -> service.resolveUser(new UsernamePasswordAuthenticationToken("missing@olp.test", null, List.of())));

        // Empty course list for instructor -> early return
        when(courseRepository.findByInstructorIdOrderByIdAsc(7)).thenReturn(List.of());
        when(courseInstructorRepository.findByInstructorId(7)).thenReturn(List.of());
        EarningsSummaryResponse noCourses = service.getEarningsSummary(instructor, null, null, null, null, null);
        assertEquals("ALL", noCourses.getPeriod());
        assertEquals("MONTH", noCourses.getGroupBy());
        assertEquals("INR", noCourses.getCurrency());
        assertEquals(0L, noCourses.getConfirmedTransactionsCount());

        // Single course owned by instructor:
        // pFullRefund: 1000 sales, refundStatus="refunded", refundAmount=null -> confirms full 1000, fee=0
        // pRawPartial: 1000 sales, refundStatus="none", refundAmount=400 -> confirms 400 partial refund, netSales=600, fee=120 -> unpaidBalance
        when(courseRepository.findById(10)).thenReturn(Optional.of(course1));
        Payment pFullRefund = new Payment();
        pFullRefund.setId(301);
        pFullRefund.setOrderId("ORD-301");
        pFullRefund.setCourse(course1);
        pFullRefund.setStudent(student);
        pFullRefund.setAmount(new BigDecimal("1000.00"));
        pFullRefund.setRefundStatus("refunded");
        pFullRefund.setRefundAmount(null);
        pFullRefund.setCreatedAt(LocalDateTime.of(2026, 11, 10, 12, 0));

        Payment pRawPartial = new Payment();
        pRawPartial.setId(302);
        pRawPartial.setOrderId("ORD-302");
        pRawPartial.setCourse(course1);
        pRawPartial.setStudent(student);
        pRawPartial.setAmount(new BigDecimal("1000.00"));
        pRawPartial.setPlatformFee(new BigDecimal("200.00")); // proportional: 200 * 600 / 1000 = 120.00
        pRawPartial.setRefundStatus("none");
        pRawPartial.setRefundAmount(new BigDecimal("400.00"));
        pRawPartial.setCreatedAt(LocalDateTime.of(2026, 11, 11, 12, 0));

        when(paymentRepository.findConfirmedPaymentsForEarnings(eq(java.util.Collections.singleton(10)), any(), any()))
                .thenReturn(List.of(pFullRefund, pRawPartial));

        InstructorEarning ieDelay = new InstructorEarning();
        ieDelay.setPayment(pRawPartial);
        ieDelay.setPayoutStatus("delayed");
        when(instructorEarningRepository.findByCourseIdOrderByCreatedAtDesc(10)).thenReturn(List.of(ieDelay));
        when(financialGovernanceService.withholdingRate()).thenReturn(new BigDecimal("0.10"));
        when(financialGovernanceService.commissionTaxRate()).thenReturn(new BigDecimal("0.18"));
        // Invalid number string in paymentPolicyService falls back cleanly to defaults
        when(paymentPolicyService.forOrder(any())).thenReturn(Map.of("commissionRate", "NaN", "taxRate", "0.18"));
        when(royaltyRefundService.debt(7)).thenReturn(BigDecimal.ZERO);

        EarningsSummaryResponse dayRes = service.getEarningsSummary(
                instructor, 10, "CUSTOM", "2026-11-01T00:00:00", "2026-11-30T23:59:59", "DAY");
        // netSales=600, fee=120, baseComm=120/1.18=101.69, commTax=18.31, royalty=480, tds=48.00, taxes=66.31, net=432.00
        assertEquals("DAY", dayRes.getGroupBy());
        assertEquals(new BigDecimal("2000.00"), dayRes.getTotalSales());
        assertEquals(new BigDecimal("1400.00"), dayRes.getTotalRefunds());
        assertEquals(new BigDecimal("101.69"), dayRes.getTotalCommission());
        assertEquals(new BigDecimal("18.31"), dayRes.getTotalCommissionTax());
        assertEquals(new BigDecimal("48.00"), dayRes.getTotalWithholdingTax());
        assertEquals(new BigDecimal("66.31"), dayRes.getTotalTaxes());
        assertEquals(new BigDecimal("432.00"), dayRes.getNetEarnings());
        assertEquals(new BigDecimal("432.00"), dayRes.getUnpaidBalanceAmount());
        assertEquals(2L, dayRes.getRefundedTransactionsCount());
        assertEquals(2, dayRes.getPeriodSeries().size());
        assertEquals("2026-11-10", dayRes.getPeriodSeries().get(0).getPeriodLabel());
        assertEquals(100.0, dayRes.getCourseBreakdowns().get(0).getShareOfTotalEarningsPercentage());

        // Admin transactions page beyond bounds + loadEarningMap findAll
        when(courseRepository.findAll()).thenReturn(List.of(course1));
        when(instructorEarningRepository.findAll()).thenReturn(List.of(ieDelay));
        Map<String, Object> adminBeyond = service.getEarningsTransactions(admin, null, "ALL", null, null, 3, 1);
        assertEquals(2, adminBeyond.get("totalElements"));
        assertTrue(((List<?>) adminBeyond.get("transactions")).isEmpty());
        assertEquals(0, service.getEarningsSummary(admin, 10, "ALL", null, null, "MONTH")
                .getOutstandingRefundDebt().signum());
    }
}
