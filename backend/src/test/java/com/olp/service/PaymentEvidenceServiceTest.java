package com.olp.service;

import com.olp.entity.Course;
import com.olp.entity.CourseStatus;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentEvidenceServiceTest {

    @Mock private PaymentAuditService audit;
    @Mock private PaymentRepository payments;

    private PaymentEvidenceService service;
    private User student;
    private User otherStudent;
    private User admin;
    private Course course;
    private Payment payment;

    @BeforeEach
    void setUp() {
        service = new PaymentEvidenceService(audit, payments);
        student = new User("Alice", "alice@olp.com", "pw", "student", "active");
        student.setId(10);
        otherStudent = new User("Bob", "bob@olp.com", "pw", "student", "active");
        otherStudent.setId(11);
        admin = new User("Admin", "adm@olp.com", "pw", "admin", "active");
        admin.setId(1);
        course = new Course(admin, "Cloud", "Desc", CourseStatus.PUBLISHED);
        course.setId(25);
        payment = new Payment("ORD-55", student, course, new BigDecimal("500.00"), "INR");
        payment.setStatus("success");
    }

    @Test
    void accept_validatesAuthOwnershipPolicyVersionAndRecordsAudit() {
        assertThrows(AccessDeniedException.class, () -> service.accept(null, "ORD-55", CheckoutPolicy.VERSION));

        when(payments.findByOrderIdForUpdate("MISSING")).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.accept(student, "MISSING", CheckoutPolicy.VERSION));

        when(payments.findByOrderIdForUpdate("ORD-55")).thenReturn(Optional.of(payment));
        assertThrows(AccessDeniedException.class, () -> service.accept(otherStudent, "ORD-55", CheckoutPolicy.VERSION));
        assertThrows(IllegalArgumentException.class, () -> service.accept(student, "ORD-55", "old-v0"));

        service.accept(student, "ORD-55", CheckoutPolicy.VERSION);
        verify(audit).record(eq("accepted-policy-ORD-55"), eq("order.policy.accepted"),
                argThat(m -> "ORD-55".equals(m.get("orderId"))
                        && Integer.valueOf(10).equals(m.get("studentId"))
                        && Integer.valueOf(25).equals(m.get("courseId"))));
    }

    @Test
    void evidence_enforcesAdminReturnsSnapshotsAndFiltersAccessHistory() {
        assertThrows(AccessDeniedException.class, () -> service.evidence(null, "ORD-55"));
        assertThrows(AccessDeniedException.class, () -> service.evidence(student, "ORD-55"));

        when(payments.findByOrderId("MISSING")).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.evidence(admin, "MISSING"));

        when(payments.findByOrderId("ORD-55")).thenReturn(Optional.of(payment));
        when(audit.exists("enrollment-ORD-55")).thenReturn(true);
        when(audit.get("enrollment-ORD-55")).thenReturn(Map.of("enrolled", true));
        when(audit.exists("accepted-policy-ORD-55")).thenReturn(false);
        when(audit.list("course.access")).thenReturn(List.of(
                Map.of("studentId", 10, "courseId", 25, "ts", "t1"),
                Map.of("studentId", 10, "courseId", 99, "ts", "t2"),
                Map.of("studentId", 99, "courseId", 25, "ts", "t3")
        ));

        Map<String, Object> res = service.evidence(admin, "ORD-55");
        assertEquals("ORD-55", res.get("orderId"));
        assertEquals(10, res.get("studentId"));
        assertEquals(25, res.get("courseId"));
        assertEquals("success", res.get("paymentStatus"));
        assertEquals(Map.of("enrolled", true), res.get("enrollmentSnapshot"));
        assertEquals(Map.of(), res.get("policyAcceptance"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> history = (List<Map<String, Object>>) res.get("accessHistory");
        assertEquals(1, history.size());
        assertEquals("t1", history.get(0).get("ts"));
    }
}
