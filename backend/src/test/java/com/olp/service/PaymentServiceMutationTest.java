package com.olp.service;

import com.olp.dto.CreatePaymentOrderRequest;
import com.olp.dto.PaymentOrderResponse;
import com.olp.dto.PaymentTransactionResponse;
import com.olp.entity.Course;
import com.olp.entity.CourseStatus;
import com.olp.entity.DiscountType;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.exception.PaymentOrderExpiredException;
import com.olp.repository.CourseRepository;
import com.olp.repository.EnrollmentRepository;
import com.olp.repository.InstructorEarningRepository;
import com.olp.repository.PaymentRepository;
import com.olp.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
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
class PaymentServiceMutationTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private InstructorEarningRepository instructorEarningRepository;
    @Mock private CouponService couponService;
    @Mock private EmailService emailService;
    @Mock private InvoiceService invoiceService;
    @Mock private UserRepository userRepository;
    @Mock private WalletService walletService;
    @Mock private PaymentPolicyService policies;
    @Mock private PaymentGateway gateway;
    @Mock private FraudDetectionService fraud;
    @Mock private PaymentSettlementService settlement;
    @Mock private PaymentAuditService audit;

    private PaymentService service;
    private User student;
    private User otherStudent;
    private User instructor;
    private User admin;
    private Course course;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        service = new PaymentService(paymentRepository, courseRepository, enrollmentRepository,
                instructorEarningRepository, couponService, emailService, invoiceService, userRepository, walletService);
        ReflectionTestUtils.setField(service, "policies", policies);
        ReflectionTestUtils.setField(service, "gateway", gateway);
        ReflectionTestUtils.setField(service, "fraud", fraud);
        ReflectionTestUtils.setField(service, "settlement", settlement);
        ReflectionTestUtils.setField(service, "audit", audit);

        student = new User("Sam", "sam@olp.test", "hash", "student");
        student.setId(10);
        otherStudent = new User("Bob", "bob@olp.test", "hash", "student");
        otherStudent.setId(11);
        instructor = new User("Ada", "ada@olp.test", "hash", "instructor");
        instructor.setId(20);
        admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(1);

        course = new Course(instructor, "Java & Spring", "Desc", CourseStatus.PUBLISHED);
        course.setId(50);
        course.setPrice(new BigDecimal("1000.00"));
    }

    @Test
    void createPaymentOrder_coversEnrollmentLimitDiscountsWalletFraudPolicyAndInstantSettlement() {
        assertThrows(AccessDeniedException.class,
                () -> service.createPaymentOrder(instructor, new CreatePaymentOrderRequest(50, null, "INR")));

        Course draft = new Course(instructor, "Draft", "Desc", CourseStatus.DRAFT);
        draft.setId(51);
        when(courseRepository.findById(51)).thenReturn(Optional.of(draft));
        assertThrows(IllegalStateException.class,
                () -> service.createPaymentOrder(student, new CreatePaymentOrderRequest(51, null, "INR")));

        course.setEnrollmentLimit(5);
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(enrollmentRepository.countByCourseId(50)).thenReturn(5L);
        assertThrows(IllegalStateException.class,
                () -> service.createPaymentOrder(student, new CreatePaymentOrderRequest(50, null, "INR")));
        course.setEnrollmentLimit(null);

        when(policies.price(course)).thenReturn(new BigDecimal("1000.00"));
        CreatePaymentOrderRequest usdReq = new CreatePaymentOrderRequest(50, null, "USD");
        assertThrows(IllegalArgumentException.class, () -> service.createPaymentOrder(student, usdReq));

        // Bad policy version rejected
        course.setDiscountType(DiscountType.PERCENTAGE);
        course.setDiscountValue(new BigDecimal("10"));
        when(settlement.quote(new BigDecimal("900.00"), "INR"))
                .thenReturn(Map.of("providerCurrency", "INR", "providerAmount", new BigDecimal("900.00"), "fxRoundingInr", BigDecimal.ZERO));
        when(gateway.createGatewayOrder(any(), eq("INR"), eq("course-50"), eq("Java & Spring")))
                .thenReturn("ORD-POL-1");
        CreatePaymentOrderRequest badPolicyReq = new CreatePaymentOrderRequest(50, null, "INR");
        badPolicyReq.setPolicyAcceptedVersion("OLD");
        assertThrows(IllegalArgumentException.class, () -> service.createPaymentOrder(student, badPolicyReq));

        // Full flow: Coupon (200) + Wallet (800 -> finalPayable=0 -> instant settlement!) + Fraud + Audit
        CreatePaymentOrderRequest fullReq = new CreatePaymentOrderRequest(50, null, "INR", "SAVE200", true);
        fullReq.setPolicyAcceptedVersion(CheckoutPolicy.VERSION);
        fullReq.setPaymentMethod("saved_card");

        when(couponService.validateAndApply("SAVE200", new BigDecimal("1000.00"), student))
                .thenReturn(Map.of("discountAmount", new BigDecimal("200.00"), "couponCode", "SAVE200"));
        when(walletService.debitWallet(eq(student), eq(new BigDecimal("800.00")), any()))
                .thenReturn(new BigDecimal("800.00"));
        when(settlement.quote(new BigDecimal("0.00"), "INR"))
                .thenReturn(Map.of("providerCurrency", "INR", "providerAmount", BigDecimal.ZERO, "fxRoundingInr", BigDecimal.ZERO));
        when(gateway.createGatewayOrder(any(), eq("INR"), eq("course-50"), eq("Java & Spring")))
                .thenReturn("ORD-WALLET-1");
        when(fraud.evaluateRisk(student, new BigDecimal("800.00")))
                .thenReturn(new FraudDetectionService.RiskAssessment(25, "LOW", List.of("normal")));
        when(policies.forOrder("ORD-WALLET-1")).thenReturn(Map.of("commissionRate", "0.20", "taxRate", "0.18"));
        when(policies.value(any(), eq("commissionRate"))).thenReturn(new BigDecimal("0.20"));
        when(policies.value(any(), eq("taxRate"))).thenReturn(new BigDecimal("0.18"));
        when(settlement.forOrder(any())).thenReturn(Map.of("providerCurrency", "INR", "providerAmount", BigDecimal.ZERO));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            if (p.getId() == null) p.setId(99);
            return p;
        });
        when(invoiceService.generateInvoiceHtml(student, "ORD-WALLET-1")).thenReturn("<html>inv</html>");

        PaymentOrderResponse resp = service.createPaymentOrder(student, fullReq);
        assertEquals("ORD-WALLET-1", resp.getOrderId());
        assertEquals("success", resp.getStatus());
        assertEquals(new BigDecimal("200.00"), resp.getDiscountAmount());
        assertEquals("SAVE200", resp.getCouponCode());
        assertEquals(new BigDecimal("800.00"), resp.getWalletAmountUsed());
        assertEquals(new BigDecimal("800.00"), resp.getTotalAmount());
        assertEquals(25, resp.getRiskScore());
        assertEquals(CheckoutPolicy.VERSION, resp.getRefundPolicyVersion());
        verify(settlement).record(eq("ORD-WALLET-1"), any());
        verify(policies).snapshot("ORD-WALLET-1", course);
        verify(couponService).recordRedemption("SAVE200", new BigDecimal("200.00"), "ORD-WALLET-1", student);
        verify(instructorEarningRepository).save(any());
        verify(enrollmentRepository).save(any());
        verify(emailService).sendPaymentSuccessEmail(
                eq("sam@olp.test"), eq("Sam"), eq("Java & Spring"), eq("ORD-WALLET-1"),
                startsWith("TXN-WAL-"), eq("INV-0000000099"), eq(new BigDecimal("800.00")), isNull(), eq("<html>inv</html>"));
    }

    @Test
    void lifecycleGuardsExpiryOwnershipQueriesAndNormalization_killRemainingMutants() {
        // catalogPrice tiers (negative sentinel bypasses non-negative explicit price)
        Course ml = new Course(instructor, "Deep Learning Intro", "d", CourseStatus.PUBLISHED);
        ml.setPrice(new BigDecimal("-1"));
        assertEquals(BigDecimal.valueOf(899), PaymentService.catalogPrice(ml));
        Course spring = new Course(instructor, "Spring Boot API", "d", CourseStatus.PUBLISHED);
        spring.setPrice(new BigDecimal("-1"));
        assertEquals(BigDecimal.valueOf(799), PaymentService.catalogPrice(spring));
        Course sql = new Course(instructor, "Postgres Internals", "d", CourseStatus.PUBLISHED);
        sql.setPrice(new BigDecimal("-1"));
        assertEquals(BigDecimal.valueOf(699), PaymentService.catalogPrice(sql));
        assertEquals(BigDecimal.valueOf(499), PaymentService.catalogPrice(null));

        // normalize & resolve payment methods
        assertEquals("QR Payment", PaymentService.normalizePaymentMethod(null));
        assertEquals("Saved Card", PaymentService.normalizePaymentMethod("saved-card"));
        assertEquals("Card", PaymentService.normalizePaymentMethod("credit card"));
        assertEquals("QR Payment", PaymentService.normalizePaymentMethod("dynamic qr"));
        assertEquals("UPI", PaymentService.normalizePaymentMethod("upi_intent"));
        assertEquals("Net Banking", PaymentService.normalizePaymentMethod("net banking"));
        assertEquals("Wallet", PaymentService.normalizePaymentMethod("wallet"));
        assertEquals("Wire", PaymentService.normalizePaymentMethod("  Wire "));

        Payment pmPay = new Payment("O1", student, course, BigDecimal.TEN, "INR");
        pmPay.setPaymentMethod("saved card");
        assertEquals("Saved Card", PaymentService.resolvePaymentMethod(pmPay, null));
        assertEquals("UPI", PaymentService.resolvePaymentMethod(pmPay, "UPI"));

        // Expired order in confirmPayment + getOrderStatus releases wallet credits
        Payment expired = new Payment("ORD-EXP", student, course, new BigDecimal("200.00"), "INR");
        expired.setStatus("created");
        expired.setWalletAmountUsed(new BigDecimal("100.00"));
        expired.setCreatedAt(LocalDateTime.now().minusMinutes(20));

        when(paymentRepository.findByOrderIdForUpdate("ORD-EXP")).thenReturn(Optional.of(expired));
        assertThrows(PaymentOrderExpiredException.class, () -> service.confirmPayment("ORD-EXP"));
        assertEquals("expired", expired.getStatus());
        verify(walletService).creditWallet(student, new BigDecimal("100.00"), "Refund for expired order ORD-EXP");

        // getOrderStatus expires & returns summary
        Payment expStatus = new Payment("ORD-EXP2", student, course, new BigDecimal("200.00"), "INR");
        expStatus.setStatus("created");
        expStatus.setWalletAmountUsed(new BigDecimal("50.00"));
        expStatus.setCreatedAt(LocalDateTime.now().minusMinutes(16));
        when(paymentRepository.findByOrderIdForUpdate("ORD-EXP2")).thenReturn(Optional.of(expStatus));
        Map<String, Object> statusMap = service.getOrderStatus("ORD-EXP2");
        assertEquals("expired", statusMap.get("status"));
        assertEquals("", statusMap.get("paymentId"));
        verify(walletService).creditWallet(student, new BigDecimal("50.00"), "Refund for expired order ORD-EXP2");

        // cancelPayment skips failure email; failPayment sends failure email & releases wallet
        Payment toFail = new Payment("ORD-FAIL", student, course, new BigDecimal("300.00"), "INR");
        toFail.setStatus("created");
        toFail.setWalletAmountUsed(new BigDecimal("50.00"));
        when(paymentRepository.findByOrderIdForUpdate("ORD-FAIL")).thenReturn(Optional.of(toFail));
        PaymentTransactionResponse failRes = service.failPayment("ORD-FAIL");
        assertEquals("failed", failRes.getStatus());
        verify(emailService).sendPaymentFailedEmail("sam@olp.test", "Sam", "Java & Spring", "ORD-FAIL", "Payment was not completed.");

        Payment toCancel = new Payment("ORD-CAN", student, course, new BigDecimal("300.00"), "INR");
        toCancel.setStatus("created");
        when(paymentRepository.findByOrderIdForUpdate("ORD-CAN")).thenReturn(Optional.of(toCancel));
        assertEquals("failed", service.cancelPayment("ORD-CAN").getStatus());
        verify(emailService, times(1)).sendPaymentFailedEmail(any(), any(), any(), any(), any());

        // Ownership checks + SecurityContext in confirmPayment + simulatePaymentSuccess
        Payment otherPay = new Payment("ORD-OTH", otherStudent, course, BigDecimal.TEN, "INR");
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(student, null, "ROLE_student"));
        assertThrows(AccessDeniedException.class, () -> service.assertPaymentOwnership(
                SecurityContextHolder.getContext().getAuthentication(), otherPay));
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(admin, null, "ROLE_admin"));
        assertDoesNotThrow(() -> service.assertPaymentOwnership(
                SecurityContextHolder.getContext().getAuthentication(), otherPay));
        assertThrows(AccessDeniedException.class, () -> service.assertPaymentOwnership(
                new TestingAuthenticationToken("wrong@olp.test", null), otherPay));
        SecurityContextHolder.clearContext();

        // getStudentTransactions (filters created), getAllTransactions, transactionsPage
        Payment createdOnly = new Payment("ORD-CR", student, course, BigDecimal.TEN, "INR");
        createdOnly.setStatus("created");
        Payment settled = new Payment("ORD-OK", student, course, new BigDecimal("100.00"), "INR");
        settled.setId(5);
        settled.setStatus("success");
        settled.setInvoiceNumber("INV-5");
        settled.setRefundStatus("none");
        settled.setRefundAmount(BigDecimal.ZERO);
        settled.setRefundReason("N/A");
        settled.setDiscountAmount(BigDecimal.ONE);
        settled.setWalletAmountUsed(BigDecimal.TEN);
        settled.setCouponCode("C1");
        settled.setRiskScore(12);

        when(paymentRepository.findByStudentIdOrderByCreatedAtDesc(10)).thenReturn(List.of(createdOnly, settled));
        List<PaymentTransactionResponse> stuTx = service.getStudentTransactions(student);
        assertEquals(1, stuTx.size());
        assertEquals("INV-5", stuTx.get(0).getInvoiceNumber());
        assertEquals(12, stuTx.get(0).getRiskScore());

        assertThrows(AccessDeniedException.class, () -> service.getAllTransactions(student));
        when(paymentRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(settled));
        assertEquals(1, service.getAllTransactions(admin).size());

        assertThrows(AccessDeniedException.class, () -> service.transactionsPage(student, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> service.transactionsPage(admin, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> service.transactionsPage(admin, 0, 201));
        when(paymentRepository.findAllByOrderByCreatedAtDescIdDesc(PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(settled)));
        Map<String, Object> pageMap = service.transactionsPage(admin, 0, 10);
        assertEquals(1L, pageMap.get("totalElements"));
        assertEquals(1, ((List<?>) pageMap.get("content")).size());
    }
}
