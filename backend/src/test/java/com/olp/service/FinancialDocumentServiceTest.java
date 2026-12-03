package com.olp.service;

import com.olp.entity.Course;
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
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinancialDocumentServiceTest {

    @Mock private PaymentAuditService audit;
    @Mock private PaymentRepository payments;
    @Mock private PaymentPolicyService policies;

    private FinancialDocumentService service;
    private User instructor;
    private User otherInstructor;
    private User admin;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new FinancialDocumentService(audit, payments, policies);
        instructor = new User("Ada", "ada@olp.test", "hash", "instructor");
        instructor.setId(5);
        otherInstructor = new User("Bob", "bob@olp.test", "hash", "instructor");
        otherInstructor.setId(6);
        admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(1);
        student = new User("Sam", "sam@olp.test", "hash", "student");
        student.setId(9);
        course = new Course(instructor, "Java", "Desc", (com.olp.entity.CourseStatus) null);
        course.setId(10);
    }

    @Test
    void payoutStatement_rendersEscapedHtmlAndEnforcesOwnershipAndReferenceFormat() {
        assertThrows(AccessDeniedException.class, () -> service.payoutStatement(student, "IMPS-SIM-1"));
        assertThrows(IllegalArgumentException.class, () -> service.payoutStatement(instructor, "BAD-REF"));

        when(audit.get("IMPS-SIM-42")).thenReturn(Map.of(
                "instructorId", 5,
                "grossRoyalty", "800.00",
                "withholdingRate", "0.10",
                "withholdingAmount", "80.00",
                "refundDebtRecovered", "20.00",
                "amount", "700.00",
                "account", "<script>alert(1)</script> •••• 6789",
                "recordedAt", "2026-11-20T10:00"
        ));

        assertThrows(AccessDeniedException.class, () -> service.payoutStatement(otherInstructor, "IMPS-SIM-42"));

        String html = service.payoutStatement(instructor, "IMPS-SIM-42");
        assertTrue(html.contains("<!DOCTYPE html>"));
        assertTrue(html.contains("Instructor payout and withholding statement"));
        assertTrue(html.contains("10.00%"));
        assertTrue(html.contains("700.00"));
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(html.contains("<script>"));

        String adminHtml = service.payoutStatement(admin, "IMPS-SIM-42");
        assertTrue(adminHtml.contains("IMPS-SIM-42"));
    }

    @Test
    void commissionInvoice_computesBaseAndTaxEnforcesOwnershipAndSettledState() {
        when(payments.findByOrderId("MISSING")).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.commissionInvoice(admin, "MISSING"));

        Payment p = new Payment();
        p.setOrderId("ORD-1");
        p.setCourse(course);
        p.setInvoiceNumber("INV-1");
        p.setStatus("created");
        p.setPlatformFee(new BigDecimal("118.00"));
        when(payments.findByOrderId("ORD-1")).thenReturn(Optional.of(p));

        assertThrows(AccessDeniedException.class, () -> service.commissionInvoice(otherInstructor, "ORD-1"));
        assertThrows(IllegalStateException.class, () -> service.commissionInvoice(instructor, "ORD-1"));

        p.setStatus("success");
        when(policies.forOrder("ORD-1")).thenReturn(Map.of("commissionTaxRate", "0.18"));

        String html = service.commissionInvoice(instructor, "ORD-1");
        assertTrue(html.contains("COM-INV-1"));
        assertTrue(html.contains("18.00%"));
        assertTrue(html.contains("100.00"));
        assertTrue(html.contains("18.00"));
        assertTrue(html.contains("118.00"));
    }
}
