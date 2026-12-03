package com.olp.service;

import com.olp.dto.PaymentOrderResponse;
import com.olp.dto.PaymentTransactionResponse;
import com.olp.entity.Course;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseRepository;
import com.olp.repository.EnrollmentRepository;
import com.olp.repository.InstructorEarningRepository;
import com.olp.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StripePaymentServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private InstructorEarningRepository instructorEarningRepository;
    @Mock private PaymentService lifecycle;

    private StripePaymentService service;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new StripePaymentService(courseRepository, enrollmentRepository, paymentRepository, instructorEarningRepository);
        student = new User("Sam", "sam@olp.test", "hash", "student");
        student.setId(5);
        course = new Course(student, "Algorithms", "Desc", (com.olp.entity.CourseStatus) null);
        course.setId(10);
        course.setPrice(new BigDecimal("499.00"));
    }

    @Test
    void createLocalPayment_usesLifecycleWhenPresentAndFallsBackToLocalCreationWhenAbsent() {
        Payment persisted = new Payment("ORD-1", student, course, new BigDecimal("499.00"), "INR");
        persisted.setId(77);

        // With lifecycle injected
        ReflectionTestUtils.setField(service, "lifecycle", lifecycle);
        PaymentOrderResponse orderResp = new PaymentOrderResponse();
        orderResp.setOrderId("ORD-1");
        when(lifecycle.createPaymentOrder(eq(student), any())).thenReturn(orderResp);
        when(paymentRepository.findByOrderId("ORD-1")).thenReturn(Optional.of(persisted));

        PaymentTransactionResponse viaLifecycle = service.createLocalPayment(student, 10, new BigDecimal("499.00"));
        assertEquals("ORD-1", viaLifecycle.getOrderId());
        assertEquals(77, viaLifecycle.getId());

        // Fallback path when lifecycle is null
        ReflectionTestUtils.setField(service, "lifecycle", null);
        when(courseRepository.findById(999)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.createLocalPayment(student, 999, BigDecimal.TEN));

        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(5, 10)).thenReturn(true);
        when(paymentRepository.save(any())).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(12);
            return p;
        });

        PaymentTransactionResponse local = service.createLocalPayment(student, 10, BigDecimal.ZERO);
        assertEquals("created", local.getStatus());
        assertEquals(new BigDecimal("499.00"), local.getAmount());
        assertEquals("INV-0000000012", local.getInvoiceNumber());
    }
}
