package com.olp.service;

import com.olp.dto.InstructorEarningsResponse;
import com.olp.entity.Course;
import com.olp.entity.CourseStatus;
import com.olp.entity.InstructorEarning;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.InstructorEarningRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for InstructorPayoutService based on User Stories:
 * - US-PG07 & US-PG08: Instructor earnings calculation, sales ledger, and payout settlement
 */
@ExtendWith(MockitoExtension.class)
class InstructorPayoutServiceTest {

    @Mock
    private InstructorEarningRepository earningRepository;

    @InjectMocks
    private InstructorPayoutService payoutService;

    private User instructor;
    private User admin;
    private User student;
    private Course course;
    private Payment payment;

    @BeforeEach
    void setUp() {
        instructor = new User("Dr. Sarah Chen", "sarah@instructor.com", "hash", "instructor", "active");
        instructor.setId(201);

        admin = new User("Platform Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);

        student = new User("Alice", "alice@student.com", "hash", "student", "active");
        student.setId(101);

        course = new Course(instructor, "Cloud Microservices", "Spring Cloud", CourseStatus.PUBLISHED);
        course.setId(5);

        payment = new Payment("OLP-EARN-1", student, course, new BigDecimal("1000.00"), "INR");
        payment.setId(1);
        payment.setStatus("success");
    }

    @Test
    @DisplayName("US-PG07 & US-PG08: getEarningsReport computes lifetime gross, platform fee, and net royalties")
    void testGetEarningsReport_Success_AggregatesRoyalties() {
        // Earning 1: ₹1000 gross -> Platform ₹200, Net ₹800, unpaid
        InstructorEarning e1 = new InstructorEarning(
                instructor, course, payment,
                new BigDecimal("1000.00"), new BigDecimal("200.00"), new BigDecimal("800.00")
        );
        e1.setId(1);
        e1.setPayoutStatus("unpaid");
        e1.setCreatedAt(LocalDateTime.now());

        // Earning 2: ₹500 gross -> Platform ₹100, Net ₹400, paid
        InstructorEarning e2 = new InstructorEarning(
                instructor, course, payment,
                new BigDecimal("500.00"), new BigDecimal("100.00"), new BigDecimal("400.00")
        );
        e2.setId(2);
        e2.setPayoutStatus("paid");
        e2.setCreatedAt(LocalDateTime.now());

        when(earningRepository.findByInstructorIdOrderByCreatedAtDesc(201)).thenReturn(List.of(e1, e2));

        InstructorEarningsResponse report = payoutService.getEarningsReport(instructor);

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
        InstructorEarning earning = new InstructorEarning(
                instructor, course, payment,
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
        InstructorEarning earning = new InstructorEarning(instructor, course, payment,
                new BigDecimal("200.00"), new BigDecimal("40.00"), new BigDecimal("160.00"));
        earning.setPayoutStatus("unpaid");
        when(earningRepository.findByInstructorIdOrderByCreatedAtDesc(201)).thenReturn(List.of(earning));
        for (String status : List.of("refunded", "pending")) {
            payment.setRefundStatus(status);
            assertEquals(0, payoutService.getEarningsReport(instructor).getUnpaidBalance().signum());
        }
        payment.setRefundStatus("failed");
        assertEquals(new BigDecimal("160.00"), payoutService.getEarningsReport(instructor).getUnpaidBalance());
    }
}
