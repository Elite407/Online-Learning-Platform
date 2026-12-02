package com.olp.service;

import com.olp.entity.Course;
import com.olp.entity.CourseStatus;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests for OrderExpirationService based on User Stories:
 * - Checkout expiry: Session timeout, stale order auto-expiration, and wallet credit restoration
 */
@ExtendWith(MockitoExtension.class)
class OrderExpirationServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private WalletService walletService;

    @InjectMocks
    private OrderExpirationService orderExpirationService;

    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        student = new User("Alice Learner", "alice@test.com", "hash", "student", "active");
        student.setId(101);

        course = new Course(null, "Test Course", "Description", CourseStatus.PUBLISHED);
        course.setId(1);
    }

    @Test
    @DisplayName("Checkout expiry: Stale order older than 15 minutes is expired and wallet credits restored")
    void testExpireStaleOrders_ExpiresStaleAndRestoresWalletCredits() {
        Payment staleWithWallet = new Payment("OLP-STALE-1", student, course, new BigDecimal("499.00"), "INR");
        staleWithWallet.setStatus("created");
        staleWithWallet.setCreatedAt(LocalDateTime.now().minusMinutes(20));
        staleWithWallet.setWalletAmountUsed(new BigDecimal("100.00"));

        Payment staleNoWallet = new Payment("OLP-STALE-2", student, course, new BigDecimal("499.00"), "INR");
        staleNoWallet.setStatus("created");
        staleNoWallet.setCreatedAt(LocalDateTime.now().minusMinutes(25));
        staleNoWallet.setWalletAmountUsed(BigDecimal.ZERO);

        Payment recentOrder = new Payment("OLP-RECENT", student, course, new BigDecimal("499.00"), "INR");
        recentOrder.setStatus("created");
        recentOrder.setCreatedAt(LocalDateTime.now().minusMinutes(5));

        Payment confirmedOrder = new Payment("OLP-SUCCESS", student, course, new BigDecimal("499.00"), "INR");
        confirmedOrder.setStatus("success");
        confirmedOrder.setCreatedAt(LocalDateTime.now().minusMinutes(30));

        when(paymentRepository.findExpiredOrderIds(any())).thenReturn(List.of(staleWithWallet.getOrderId(),staleNoWallet.getOrderId()));
        when(paymentRepository.findByOrderIdForUpdate(staleWithWallet.getOrderId())).thenReturn(java.util.Optional.of(staleWithWallet));
        when(paymentRepository.findByOrderIdForUpdate(staleNoWallet.getOrderId())).thenReturn(java.util.Optional.of(staleNoWallet));

        int expiredCount = orderExpirationService.expireStaleOrders();

        assertEquals(2, expiredCount);

        // Verify status and failure reason updated
        assertEquals("expired", staleWithWallet.getStatus());
        assertTrue(staleWithWallet.getFailureReason().contains("Checkout authorization session timed out"));
        assertEquals("expired", staleNoWallet.getStatus());

        // Verify wallet restored for staleWithWallet
        verify(walletService).creditWallet(eq(student), eq(new BigDecimal("100.00")), contains("Auto-refund from expired checkout order OLP-STALE-1"));

        // Verify recent & already successful orders were untouched
        assertEquals("created", recentOrder.getStatus());
        assertEquals("success", confirmedOrder.getStatus());
        verify(paymentRepository, times(2)).save(any(Payment.class));
    }

    @Test
    @DisplayName("Checkout expiry: No orders to expire when all orders are active or confirmed")
    void testExpireStaleOrders_NoMatchingOrders_ReturnsZero() {
        Payment recentOrder = new Payment("OLP-RECENT", student, course, new BigDecimal("499.00"), "INR");
        recentOrder.setStatus("created");
        recentOrder.setCreatedAt(LocalDateTime.now().minusMinutes(2));

        when(paymentRepository.findExpiredOrderIds(any())).thenReturn(List.of());

        int expiredCount = orderExpirationService.expireStaleOrders();

        assertEquals(0, expiredCount);
        verify(paymentRepository, never()).save(any());
        verify(walletService, never()).creditWallet(any(), any(), any());
    }
}
