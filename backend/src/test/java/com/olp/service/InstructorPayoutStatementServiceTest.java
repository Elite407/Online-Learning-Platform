package com.olp.service;

import com.olp.dto.PayoutStatementCorrectionRequest;
import com.olp.dto.PayoutStatementGenerateRequest;
import com.olp.dto.PayoutStatementResponse;
import com.olp.entity.Course;
import com.olp.entity.InstructorPayout;
import com.olp.entity.InstructorPayoutAccount;
import com.olp.entity.InstructorPayoutStatement;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseRepository;
import com.olp.repository.InstructorPayoutRepository;
import com.olp.repository.InstructorPayoutStatementRepository;
import com.olp.repository.PaymentRepository;
import com.olp.repository.UserRepository;
import com.olp.repository.WalletRepository;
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
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InstructorPayoutStatementServiceTest {

    @Mock private InstructorPayoutStatementRepository statementRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private InstructorPayoutRepository payoutRepository;
    @Mock private UserRepository userRepository;
    @Mock private WalletRepository lockRepository;
    @Mock private PaymentPolicyService paymentPolicyService;
    @Mock private FinancialGovernanceService governanceService;
    @Mock private InstructorPayoutAccountService payoutAccountService;
    @Mock private PaymentAuditService paymentAuditService;
    @Mock private PayoutStatementPdfRenderer pdfRenderer;

    private InstructorPayoutStatementService service;
    private User instructor;
    private User otherInstructor;
    private User admin;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new InstructorPayoutStatementService(
                statementRepository, courseRepository, paymentRepository, payoutRepository,
                userRepository, lockRepository, paymentPolicyService, governanceService,
                payoutAccountService, paymentAuditService, pdfRenderer
        );
        instructor = new User("Ada", "ada@olp.test", "hash", "instructor");
        instructor.setId(7);
        otherInstructor = new User("Grace", "grace@olp.test", "hash", "instructor");
        otherInstructor.setId(8);
        admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(1);
        student = new User("Student", "student@olp.test", "hash", "student");
        student.setId(20);
        course = new Course(instructor, "Distributed Systems", "Desc", (com.olp.entity.CourseStatus) null);
        course.setId(55);
    }

    private void stubRates(String commission, String gst, String tds) {
        when(paymentPolicyService.current()).thenReturn(Map.of("commissionRate", commission));
        when(governanceService.commissionTaxRate()).thenReturn(new BigDecimal(gst));
        when(governanceService.withholdingRate()).thenReturn(new BigDecimal(tds));
    }

    @Test
    void resolveUser_andGetRates_handlePrincipalEmailFallbackAndUnauthenticated() {
        TestingAuthenticationToken unauth = new TestingAuthenticationToken("x", "y");
        unauth.setAuthenticated(false);
        assertThrows(AccessDeniedException.class, () -> service.resolveUser(null));
        assertThrows(AccessDeniedException.class, () -> service.resolveUser(unauth));

        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken(instructor, null, List.of())));
        when(userRepository.findByEmail("ada@olp.test")).thenReturn(Optional.of(instructor));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken("ada@olp.test", null, List.of())));
        when(userRepository.findByEmail("none@olp.test")).thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class,
                () -> service.resolveUser(new UsernamePasswordAuthenticationToken("none@olp.test", null, List.of())));

        stubRates("bad-rate", "0.18", "0.10");
        Map<String, Object> rates = service.getCurrentAdminTaxRates();
        assertEquals(new BigDecimal("0.20"), rates.get("commissionRate"));
        assertEquals(new BigDecimal("0.18"), rates.get("commissionGstRate"));
        assertEquals(new BigDecimal("0.10"), rates.get("tdsRate"));
    }

    @Test
    void generateStatement_validatesPeriodComputesCommissionGstTdsAndPreventsOverwrite() {
        assertThrows(AccessDeniedException.class,
                () -> service.generateStatement(student, new PayoutStatementGenerateRequest()));
        assertThrows(IllegalArgumentException.class,
                () -> service.generateStatement(instructor, null));

        PayoutStatementGenerateRequest crossInstructor = new PayoutStatementGenerateRequest();
        crossInstructor.setInstructorId(99);
        assertThrows(AccessDeniedException.class, () -> service.generateStatement(instructor, crossInstructor));

        PayoutStatementGenerateRequest badMonth = new PayoutStatementGenerateRequest();
        badMonth.setMonth("2026-99");
        assertThrows(IllegalArgumentException.class, () -> service.generateStatement(instructor, badMonth));

        PayoutStatementGenerateRequest reversedDates = new PayoutStatementGenerateRequest();
        reversedDates.setStartDate("2026-11-15");
        reversedDates.setEndDate("2026-11-01");
        assertThrows(IllegalArgumentException.class, () -> service.generateStatement(instructor, reversedDates));

        PayoutStatementGenerateRequest badPeriodType = new PayoutStatementGenerateRequest();
        badPeriodType.setStartDate("2026-11-01");
        badPeriodType.setEndDate("2026-11-30");
        badPeriodType.setPeriodType("WEEKLY");
        assertThrows(IllegalArgumentException.class, () -> service.generateStatement(instructor, badPeriodType));

        // Duplicate series raises IllegalStateException (DR-PY06 immutability)
        PayoutStatementGenerateRequest validMonth = new PayoutStatementGenerateRequest();
        validMonth.setMonth("2026-11");
        InstructorPayoutStatement prior = new InstructorPayoutStatement();
        prior.setVersionNumber(1);
        prior.setStatementNumber("STMT-2026-11-I7-V1");
        when(statementRepository.findBySeriesKeyOrderByVersionDesc("I7-20261101_20261130"))
                .thenReturn(List.of(prior));
        assertThrows(IllegalStateException.class, () -> service.generateStatement(instructor, validMonth));

        // Full generation with 1 regular sale + 1 partially refunded split-tender sale + 1 settled payout
        stubRates("0.20", "0.18", "0.10");
        when(statementRepository.findBySeriesKeyOrderByVersionDesc("I7-20261101_20261130"))
                .thenReturn(List.of());
        when(courseRepository.findByInstructorId(7)).thenReturn(List.of(course));

        Payment pFull = new Payment();
        pFull.setCourse(course);
        pFull.setAmount(new BigDecimal("1000.00"));
        pFull.setWalletAmountUsed(BigDecimal.ZERO);
        pFull.setPlatformFee(new BigDecimal("236.00"));
        pFull.setRefundStatus("none");

        Payment pPartialRefund = new Payment();
        pPartialRefund.setCourse(course);
        pPartialRefund.setAmount(new BigDecimal("300.00"));
        pPartialRefund.setWalletAmountUsed(new BigDecimal("200.00"));
        pPartialRefund.setPlatformFee(new BigDecimal("100.00"));
        pPartialRefund.setRefundStatus("refunded");
        pPartialRefund.setRefundAmount(new BigDecimal("250.00"));

        when(paymentRepository.findConfirmedPaymentsForEarnings(eq(List.of(55)), any(), any()))
                .thenReturn(List.of(pFull, pPartialRefund));

        InstructorPayout settled = new InstructorPayout();
        settled.setStatus("successful");
        settled.setAmount(new BigDecimal("500.00"));
        settled.setPayoutDate(LocalDateTime.of(2026, 11, 20, 12, 0));
        when(payoutRepository.findByInstructorIdOrderByPayoutDateDesc(7)).thenReturn(List.of(settled));

        InstructorPayoutAccount account = new InstructorPayoutAccount();
        account.setMaskedPan("AB•••••34F");
        account.setAccountType("BANK");
        account.setMaskedAccount("•••• 6789");
        when(payoutAccountService.findByInstructorId(7)).thenReturn(Optional.of(account));

        when(statementRepository.save(any())).thenAnswer(inv -> {
            InstructorPayoutStatement s = inv.getArgument(0);
            s.setId(44);
            return s;
        });

        PayoutStatementResponse resp = service.generateStatement(instructor, validMonth);
        assertEquals(44, resp.getId());
        assertEquals("STMT-2026-11-I7-V1", resp.getStatementNumber());
        assertEquals("ISSUED", resp.getStatus());
        assertTrue(resp.isLatest());
        assertEquals(new BigDecimal("1500.00"), resp.getGrossSales());
        assertEquals(new BigDecimal("250.00"), resp.getRefundsAmount());
        assertEquals(new BigDecimal("1250.00"), resp.getNetSales());
        // pFull fee = 236.00, pPartialRefund netFee = 100 * 250 / 500 = 50.00 -> totalCommission 286.00
        assertEquals(new BigDecimal("286.00"), resp.getTotalCommission());
        assertEquals(new BigDecimal("964.00"), resp.getGrossRoyalty());
        assertEquals(new BigDecimal("96.40"), resp.getTdsAmount());
        assertEquals(new BigDecimal("867.60"), resp.getNetPayableAmount());
        assertEquals(2, resp.getConfirmedTransactionsCount());
        assertEquals(1, resp.getPayoutsCount());
        assertEquals(new BigDecimal("500.00"), resp.getPaidOutInPeriod());
        assertEquals("AB•••••34F", resp.getMaskedPan());
        assertEquals("BANK •••• 6789", resp.getMaskedPayoutAccount());
        assertEquals(1, resp.getCourseLineItems().size());
        assertNotNull(resp.getSha256Digest());
        assertEquals("/api/instructor/payout-statements/44/pdf", resp.getPdfDownloadUrl());
        verify(lockRepository, times(2)).lockStudent(7);
        verify(paymentAuditService).record(startsWith("stmt-"), eq("payout.statement.issued"), any());
    }

    @Test
    void correctStatementListGetVersionsAndRenderPdf_enforceImmutabilityAndAuthorization() {
        InstructorPayoutStatement v1 = new InstructorPayoutStatement();
        v1.setId(10);
        v1.setStatementNumber("STMT-20261101-20261115-I7-V1");
        v1.setStatementSeriesKey("I7-20261101_20261115");
        v1.setVersionNumber(1);
        v1.setInstructor(instructor);
        v1.setPeriodType("CUSTOM");
        v1.setPeriodLabel("2026-11-01 to 2026-11-15");
        v1.setPeriodStart(LocalDateTime.of(2026, 11, 1, 0, 0));
        v1.setPeriodEnd(LocalDateTime.of(2026, 11, 15, 23, 59));
        v1.setStatus("ISSUED");
        v1.setIsLatest(Boolean.TRUE);
        v1.setNetPayableAmount(new BigDecimal("500.00"));

        when(statementRepository.findByIdWithUsers(10)).thenReturn(Optional.of(v1));
        when(statementRepository.findByIdWithUsers(999)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getStatement(instructor, 999));
        assertThrows(AccessDeniedException.class, () -> service.getStatement(otherInstructor, 10));

        PayoutStatementCorrectionRequest shortReason = new PayoutStatementCorrectionRequest();
        shortReason.setCorrectionReason("abc");
        assertThrows(IllegalArgumentException.class, () -> service.correctStatement(admin, 10, shortReason));

        // Non-admin cannot pass non-zero manual monetary adjustment
        PayoutStatementCorrectionRequest instructorAdj = new PayoutStatementCorrectionRequest();
        instructorAdj.setCorrectionReason("Instructor trying adjustment");
        instructorAdj.setAdjustmentAmount(new BigDecimal("50.00"));
        assertThrows(AccessDeniedException.class, () -> service.correctStatement(instructor, 10, instructorAdj));

        stubRates("0.20", "0.18", "0.10");
        when(courseRepository.findByInstructorId(7)).thenReturn(List.of());
        when(payoutRepository.findByInstructorIdOrderByPayoutDateDesc(7)).thenReturn(List.of());
        when(payoutAccountService.findByInstructorId(7)).thenReturn(Optional.empty());
        when(statementRepository.findBySeriesKeyOrderByVersionDesc("I7-20261101_20261115"))
                .thenReturn(List.of(v1));
        when(statementRepository.save(any())).thenAnswer(inv -> {
            InstructorPayoutStatement s = inv.getArgument(0);
            if (s.getId() == null) s.setId(11);
            return s;
        });

        PayoutStatementCorrectionRequest adminCorrection = new PayoutStatementCorrectionRequest();
        adminCorrection.setCorrectionReason("TDS withholding credit adjustment");
        adminCorrection.setAdjustmentAmount(new BigDecimal("125.50"));

        PayoutStatementResponse v2 = service.correctStatement(admin, 10, adminCorrection);
        assertEquals("SUPERSEDED", v1.getStatus());
        assertFalse(v1.getIsLatest());
        assertEquals(2, v2.getVersionNumber());
        assertEquals(10, v2.getSupersedesStatementId());
        assertEquals(new BigDecimal("125.50"), v2.getAdjustmentAmount());
        assertEquals(new BigDecimal("125.50"), v2.getNetPayableAmount());
        verify(paymentAuditService).record(startsWith("stmt-"), eq("payout.statement.corrected"), any());

        // List pagination & filtering
        assertThrows(IllegalArgumentException.class,
                () -> service.listStatements(admin, null, true, "ALL", -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> service.listStatements(admin, null, true, "BAD", 0, 10));
        assertThrows(AccessDeniedException.class,
                () -> service.listStatements(instructor, 99, true, "ALL", 0, 10));

        InstructorPayoutStatement v2Entity = new InstructorPayoutStatement();
        v2Entity.setId(11);
        v2Entity.setStatementNumber("STMT-20261101-20261115-I7-V2");
        v2Entity.setVersionNumber(2);
        v2Entity.setPeriodType("CUSTOM");
        v2Entity.setIsLatest(Boolean.TRUE);
        v2Entity.setInstructor(instructor);
        when(statementRepository.findByInstructorIdOrderByPeriodDesc(7)).thenReturn(List.of(v2Entity, v1));

        Map<String, Object> latestPage = service.listStatements(instructor, 7, true, "CUSTOM", 0, 10);
        assertEquals(1L, latestPage.get("totalElements"));
        assertEquals(1, ((List<?>) latestPage.get("statements")).size());

        when(pdfRenderer.renderPdf(any())).thenReturn(new byte[]{1, 2, 3});
        var pdf = service.renderStatementPdf(admin, 10);
        assertEquals("payout-statement-STMT-20261101-20261115-I7-V1.pdf", pdf.filename());
        assertArrayEquals(new byte[]{1, 2, 3}, pdf.pdfBytes());

        assertEquals(1, service.getStatementVersions(admin, 10).size());
    }
}
