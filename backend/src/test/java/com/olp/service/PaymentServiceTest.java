package com.olp.service;

import com.olp.dto.CreatePaymentOrderRequest;
import com.olp.dto.PaymentOrderResponse;
import com.olp.dto.PaymentTransactionResponse;
import com.olp.entity.*;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests for PaymentService based on User Stories:
 * - US-PG01: Process student payments in supported currencies
 * - US-PG03: Real-time transaction status (success, failure, pending)
 * - US-PG04 & US-S07: Atomic enrollment unlock ONLY on confirmed successful payment
 * - US-PG07: 80/20 revenue split and instructor royalty crediting
 */
@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private InstructorEarningRepository instructorEarningRepository;
    @Mock private CouponService couponService;
    @Mock private EmailService emailService;
    @Mock private InvoiceService invoiceService;
    @Mock private UserRepository userRepository;
    @Mock private WalletService walletService;

    @InjectMocks
    private PaymentService paymentService;

    private User student;
    private User instructor;
    private Course course;

    @BeforeEach
    void setUp() {
        student = new User("Alice Student", "alice@student.com", "hash", "student", "active");
        student.setId(101);

        instructor = new User("Dr. Sarah Chen", "sarah@instructor.com", "hash", "instructor", "active");
        instructor.setId(201);

        course = new Course(instructor, "Cloud Native Microservices", "Deep dive into Docker & K8s", CourseStatus.PUBLISHED);
        course.setId(1);
        course.setPrice(new BigDecimal("499.00"));
    }

    @Test
    @DisplayName("US-PG01: Create payment order initializes pending order with unique reference & invoice")
    void testCreatePaymentOrder_Success_US_PG01() {
        CreatePaymentOrderRequest request = new CreatePaymentOrderRequest(1, new BigDecimal("499.00"), "INR");
        when(courseRepository.findById(1)).thenReturn(Optional.of(course));

        PaymentOrderResponse response = paymentService.createPaymentOrder(student, request);

        assertNotNull(response);
        assertNotNull(response.getOrderId());
        assertTrue(response.getOrderId().startsWith("OLP-"));
        assertEquals(new BigDecimal("499.00"), response.getAmount());
        assertEquals("INR", response.getCurrency());
        assertEquals(1, response.getCourseId());
        assertEquals("Cloud Native Microservices", response.getCourseTitle());

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, atLeastOnce()).save(captor.capture());
        Payment saved = captor.getValue();
        assertEquals("created", saved.getStatus());
        assertEquals(new BigDecimal("499.00"), saved.getAmount());
        assertNotNull(saved.getInvoiceNumber());
        assertTrue(saved.getInvoiceNumber().startsWith("INV-"));
    }

    @Test
    @DisplayName("US-PG01: Create payment order with valid coupon applies discount")
    void testCreatePaymentOrder_WithValidCoupon_AppliesDiscount() {
        CreatePaymentOrderRequest request = new CreatePaymentOrderRequest(1, new BigDecimal("500.00"), "INR");
        request.setCouponCode("DISCOUNT20");

        when(courseRepository.findById(1)).thenReturn(Optional.of(course));
        when(couponService.validateAndApply(eq("DISCOUNT20"), any(BigDecimal.class), eq(student)))
                .thenReturn(Map.of("discountAmount", new BigDecimal("100.00"), "couponCode", "DISCOUNT20"));

        PaymentOrderResponse response = paymentService.createPaymentOrder(student, request);

        assertNotNull(response);
        assertEquals(new BigDecimal("399.00"), response.getAmount());
        assertEquals(new BigDecimal("100.00"), response.getDiscountAmount());
        assertEquals("DISCOUNT20", response.getCouponCode());
    }

    @Test
    @DisplayName("US-PG01: Create payment order for non-existent course throws ResourceNotFoundException")
    void testCreatePaymentOrder_CourseNotFound_ThrowsException() {
        CreatePaymentOrderRequest request = new CreatePaymentOrderRequest(999, new BigDecimal("499.00"), "INR");
        when(courseRepository.findById(999)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> paymentService.createPaymentOrder(student, request));
        verify(paymentRepository, never()).save(any());
    }

    @Test
    @DisplayName("US-PG04 & US-S07 & US-PG07: Confirm payment marks success, credits 80% instructor royalty and atomically enrolls student")
    void testConfirmPayment_Success_EnrollsStudentAndCalculatesRoyalty_US_PG04_US_S07_US_PG07() {
        Payment payment = new Payment("OLP-ORDER-123", student, course, new BigDecimal("1000.00"), "INR");
        payment.setStatus("created");
        payment.setInvoiceNumber("INV-202611-123456");

        when(paymentRepository.findByOrderIdForUpdate("OLP-ORDER-123")).thenReturn(Optional.of(payment));
        when(enrollmentRepository.existsByStudentIdAndCourseId(101, 1)).thenReturn(false);

        PaymentTransactionResponse response = paymentService.confirmPayment("OLP-ORDER-123");

        assertNotNull(response);
        assertEquals("success", response.getStatus());
        assertEquals("OLP-ORDER-123", response.getOrderId());
        assertNotNull(response.getPaymentId());

        // Verify revenue split: 20% platform commission, 80% net instructor earning
        assertEquals(new BigDecimal("200.00"), payment.getPlatformFee());
        assertEquals(new BigDecimal("800.00"), payment.getInstructorEarning());
        verify(instructorEarningRepository).save(any(InstructorEarning.class));

        // Verify atomic course enrollment (US-PG04 & US-S07)
        verify(enrollmentRepository).save(any(Enrollment.class));

        // Verify payment receipt email sent
        verify(emailService).sendPaymentSuccessEmail(
                eq("alice@student.com"), eq("Alice Student"), eq("Cloud Native Microservices"),
                eq("OLP-ORDER-123"), any(), eq("INV-202611-123456"), eq(new BigDecimal("1000.00")), any(), any()
        );
    }

    @Test
    @DisplayName("US-PG03: Idempotent payment confirmation does not duplicate enrollment or royalties")
    void testConfirmPayment_AlreadySuccess_IsIdempotent() {
        Payment payment = new Payment("OLP-ORDER-123", student, course, new BigDecimal("1000.00"), "INR");
        payment.setStatus("success");
        payment.setPaymentId("TXN-ALREADY-CONFIRMED");

        when(paymentRepository.findByOrderIdForUpdate("OLP-ORDER-123")).thenReturn(Optional.of(payment));

        PaymentTransactionResponse response = paymentService.confirmPayment("OLP-ORDER-123");

        assertEquals("success", response.getStatus());
        assertEquals("TXN-ALREADY-CONFIRMED", response.getPaymentId());
        verify(enrollmentRepository, never()).save(any());
        verify(instructorEarningRepository, never()).save(any());
    }

    @Test
    @DisplayName("US-PG04 & US-S07: Failed payment marks status failed and creates NO enrollment")
    void testFailPayment_MarksFailedAndDoesNotEnroll_US_PG04_US_S07() {
        Payment payment = new Payment("OLP-ORDER-FAIL", student, course, new BigDecimal("499.00"), "INR");
        payment.setStatus("created");

        when(paymentRepository.findByOrderIdForUpdate("OLP-ORDER-FAIL")).thenReturn(Optional.of(payment));

        PaymentTransactionResponse response = paymentService.failPayment("OLP-ORDER-FAIL");

        assertNotNull(response);
        assertEquals("failed", response.getStatus());
        assertEquals("failed", payment.getStatus());
        assertNotNull(payment.getFailureReason());

        // US-S07 acceptance criterion: Failed payment does not create a ghost/partial enrollment
        verify(enrollmentRepository, never()).save(any());
        verify(instructorEarningRepository, never()).save(any());

        // Verify student is notified via email of payment failure
        verify(emailService).sendPaymentFailedEmail(
                eq("alice@student.com"), eq("Alice Student"), eq("Cloud Native Microservices"),
                eq("OLP-ORDER-FAIL"), any()
        );
    }

    @Test
    @DisplayName("US-PG03: Retrieve real-time payment status by order ID")
    void testGetOrderStatus_ReturnsCorrectStatus_US_PG03() {
        Payment payment = new Payment("OLP-QUERY-1", student, course, new BigDecimal("299.00"), "INR");
        payment.setStatus("success");
        payment.setPaymentMethod("UPI - GPay");

        when(paymentRepository.findByOrderIdForUpdate("OLP-QUERY-1")).thenReturn(Optional.of(payment));

        Map<String, Object> status = paymentService.getOrderStatus("OLP-QUERY-1");

        assertNotNull(status);
        assertEquals("OLP-QUERY-1", status.get("orderId"));
        assertEquals("success", status.get("status"));
        assertEquals(new BigDecimal("299.00"), status.get("amount"));
        assertEquals("Cloud Native Microservices", status.get("courseTitle"));
    }

    @Test
    @DisplayName("US-PG03: Querying non-existent order status throws ResourceNotFoundException")
    void testGetOrderStatus_OrderNotFound_ThrowsException() {
        when(paymentRepository.findByOrderIdForUpdate("UNKNOWN")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> paymentService.getOrderStatus("UNKNOWN"));
    }

    @Test
    @DisplayName("US-PG01: Get student purchase transactions returns user history and filters out 'created' drafts")
    void testGetStudentTransactions_ReturnsList_AndFiltersCreatedDrafts() {
        Payment confirmed = new Payment("OLP-HIST-1", student, course, new BigDecimal("499.00"), "INR");
        confirmed.setStatus("success");

        Payment draft = new Payment("OLP-DRAFT-1", student, course, new BigDecimal("499.00"), "INR");
        draft.setStatus("created");

        when(paymentRepository.findByStudentIdOrderByCreatedAtDesc(101)).thenReturn(List.of(confirmed, draft));

        List<PaymentTransactionResponse> transactions = paymentService.getStudentTransactions(student);

        assertNotNull(transactions);
        assertEquals(1, transactions.size());
        assertEquals("OLP-HIST-1", transactions.get(0).getOrderId());
        assertEquals("success", transactions.get(0).getStatus());
    }

    @Test
    void missingStudentCannotReadTransactions() {
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> paymentService.getStudentTransactions(null));
    }

    @Test void anonymousHistoryDoesNotQueryAnyStudent() {
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> paymentService.getStudentTransactions(null));
        verifyNoInteractions(userRepository, paymentRepository);
    }

    @Test
    @DisplayName("US-PG01: Admin can retrieve all platform transactions")
    void testGetAllTransactions_AdminRole_ReturnsAll() {
        User admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        Payment payment = new Payment("OLP-ALL-1", student, course, new BigDecimal("499.00"), "INR");
        payment.setStatus("success");

        when(paymentRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(payment));

        List<PaymentTransactionResponse> result = paymentService.getAllTransactions(admin);

        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals("OLP-ALL-1", result.get(0).getOrderId());
    }

    @Test
    @DisplayName("US-PG01: Non-admin calling getAllTransactions throws AccessDeniedException")
    void testGetAllTransactions_NonAdmin_ThrowsAccessDeniedException() {
        assertThrows(AccessDeniedException.class, () -> paymentService.getAllTransactions(student));
        verify(paymentRepository, never()).findAllByOrderByCreatedAtDesc();
    }

    @Test
    @DisplayName("US-PG03: Simulate payment success delegates to confirmPayment")
    void testSimulatePaymentSuccess_DelegatesToConfirmPayment() {
        Payment payment = new Payment("OLP-SIM-1", student, course, new BigDecimal("499.00"), "INR");
        payment.setStatus("created");

        when(paymentRepository.findByOrderIdForUpdate("OLP-SIM-1")).thenReturn(Optional.of(payment));
        when(enrollmentRepository.existsByStudentIdAndCourseId(101, 1)).thenReturn(false);

        PaymentTransactionResponse resp = paymentService.simulatePaymentSuccess("OLP-SIM-1");

        assertNotNull(resp);
        assertEquals("success", resp.getStatus());
        assertEquals("OLP-SIM-1", resp.getOrderId());
    }

    @Test
    @DisplayName("US-PG02: Checkout with useWallet=true debits wallet and reduces final payable amount")
    void testCreatePaymentOrder_WithWalletDeduction() {
        CreatePaymentOrderRequest request = new CreatePaymentOrderRequest(1, new BigDecimal("500.00"), "INR");
        request.setUseWallet(true);

        when(courseRepository.findById(1)).thenReturn(Optional.of(course));

        when(walletService.debitWallet(eq(student), eq(new BigDecimal("499.00")), anyString()))
                .thenReturn(new BigDecimal("150.00"));

        PaymentOrderResponse response = paymentService.createPaymentOrder(student, request);

        assertNotNull(response);
        assertEquals(new BigDecimal("349.00"), response.getAmount()); // 499 - 150 = 349
        assertEquals(new BigDecimal("150.00"), response.getWalletAmountUsed());
        verify(walletService).debitWallet(eq(student), eq(new BigDecimal("499.00")), anyString());
    }

    @Test
    @DisplayName("US-PG02: Full wallet coverage settles payment instantly with status success and enrolls student")
    void testCreatePaymentOrder_FullWalletCoverage_InstantSettlement() {
        CreatePaymentOrderRequest request = new CreatePaymentOrderRequest(1, new BigDecimal("499.00"), "INR");
        request.setUseWallet(true);

        when(courseRepository.findById(1)).thenReturn(Optional.of(course));

        when(walletService.debitWallet(eq(student), eq(new BigDecimal("499.00")), anyString()))
                .thenReturn(new BigDecimal("499.00"));
        when(enrollmentRepository.existsByStudentIdAndCourseId(101, 1)).thenReturn(false);

        PaymentOrderResponse response = paymentService.createPaymentOrder(student, request);

        assertNotNull(response);
        assertEquals(0, BigDecimal.ZERO.compareTo(response.getAmount()));
        assertEquals(new BigDecimal("499.00"), response.getWalletAmountUsed());
        assertEquals("success", response.getStatus());

        // Verify instant enrollment
        verify(enrollmentRepository).save(any(Enrollment.class));
        verify(instructorEarningRepository).save(any(InstructorEarning.class));
    }

    @Test
    @DisplayName("US-PG03: Expired order cannot be confirmed and throws IllegalStateException")
    void testConfirmPayment_ExpiredOrder_ThrowsException() {
        Payment payment = new Payment("OLP-EXPIRED-1", student, course, new BigDecimal("499.00"), "INR");
        payment.setStatus("created");
        // Created 25 minutes ago (past 15-minute window)
        payment.setCreatedAt(java.time.LocalDateTime.now().minusMinutes(25));

        when(paymentRepository.findByOrderIdForUpdate("OLP-EXPIRED-1")).thenReturn(Optional.of(payment));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> paymentService.confirmPayment("OLP-EXPIRED-1"));
        assertTrue(ex.getMessage().contains("has expired"));
        assertEquals("expired", payment.getStatus());
        verify(paymentRepository).save(payment);
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("US-PG03: Failed order cannot later be confirmed and throws IllegalStateException")
    void testConfirmPayment_FailedOrder_ThrowsIllegalStateException() {
        Payment payment = new Payment("OLP-FAILED-1", student, course, new BigDecimal("499.00"), "INR");
        payment.setStatus("failed");

        when(paymentRepository.findByOrderIdForUpdate("OLP-FAILED-1")).thenReturn(Optional.of(payment));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> paymentService.confirmPayment("OLP-FAILED-1"));
        assertTrue(ex.getMessage().contains("failed and cannot be confirmed"));
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("US-PG02: Repeated failPayment calls do NOT credit wallet twice")
    void testFailPayment_RepeatedCalls_DoNotCreditWalletTwice() {
        Payment payment = new Payment("OLP-FAIL-WALLET", student, course, new BigDecimal("300.00"), "INR");
        payment.setStatus("created");
        payment.setWalletAmountUsed(new BigDecimal("200.00"));

        when(paymentRepository.findByOrderIdForUpdate("OLP-FAIL-WALLET")).thenReturn(Optional.of(payment));

        // First failure call
        PaymentTransactionResponse firstResp = paymentService.failPayment("OLP-FAIL-WALLET");
        assertEquals("failed", firstResp.getStatus());
        verify(walletService, times(1)).creditWallet(eq(student), eq(new BigDecimal("200.00")), anyString());
        assertEquals(BigDecimal.ZERO, payment.getWalletAmountUsed());

        // Second failure call on the same order
        PaymentTransactionResponse secondResp = paymentService.failPayment("OLP-FAIL-WALLET");
        assertEquals("failed", secondResp.getStatus());

        // Must still be only 1 wallet credit call!
        verify(walletService, times(1)).creditWallet(any(), any(), any());
    }

    @Test
    @DisplayName("US-PG07: Wallet split payment includes wallet credits in instructor earnings calculation")
    void testConfirmPayment_WithWalletPayment_IncludesWalletInRoyalty() {
        Payment payment = new Payment("OLP-SPLIT-1", student, course, new BigDecimal("300.00"), "INR");
        payment.setStatus("created");
        payment.setWalletAmountUsed(new BigDecimal("200.00")); // Total course price = 500

        when(paymentRepository.findByOrderIdForUpdate("OLP-SPLIT-1")).thenReturn(Optional.of(payment));
        when(enrollmentRepository.existsByStudentIdAndCourseId(101, 1)).thenReturn(false);

        paymentService.confirmPayment("OLP-SPLIT-1");

        // Total course gross is 300 + 200 = 500
        // Platform commission = 20% of 500 = 100
        // Instructor royalty = 80% of 500 = 400
        assertEquals(new BigDecimal("100.00"), payment.getPlatformFee());
        assertEquals(new BigDecimal("400.00"), payment.getInstructorEarning());

        ArgumentCaptor<InstructorEarning> captor = ArgumentCaptor.forClass(InstructorEarning.class);
        verify(instructorEarningRepository).save(captor.capture());
        InstructorEarning saved = captor.getValue();
        assertEquals(new BigDecimal("500.00"), saved.getGrossAmount());
        assertEquals(new BigDecimal("100.00"), saved.getPlatformCommission());
        assertEquals(new BigDecimal("400.00"), saved.getNetInstructorEarning());
    }
    @Test
    void cancellingReleasesWalletOnceWithoutSendingDeclineEmail() {
        Payment payment = new Payment("CANCEL-ORDER", student, course, new BigDecimal("298.00"), "INR");
        payment.setStatus("created");
        payment.setWalletAmountUsed(new BigDecimal("501.00"));
        when(paymentRepository.findByOrderIdForUpdate("CANCEL-ORDER")).thenReturn(Optional.of(payment));

        assertEquals("failed", paymentService.cancelPayment("CANCEL-ORDER").getStatus());
        assertEquals("failed", paymentService.cancelPayment("CANCEL-ORDER").getStatus());
        assertEquals(0, payment.getWalletAmountUsed().signum());
        verify(walletService, times(1)).creditWallet(eq(student), eq(new BigDecimal("501.00")), anyString());
        verifyNoInteractions(emailService);
    }
}
