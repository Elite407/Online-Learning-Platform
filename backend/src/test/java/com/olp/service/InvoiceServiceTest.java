package com.olp.service;

import com.olp.dto.InvoiceResponse;
import com.olp.entity.Course;
import com.olp.entity.CourseStatus;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.PaymentRepository;
import org.springframework.security.access.AccessDeniedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for InvoiceService based on User Stories:
 * - US-PG12: Transaction documentation and GST-compliant tax invoice generation
 * - Tax breakdown: Taxable base calculation, CGST 9% and SGST 9% (18% total GST)
 */
@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @InjectMocks
    private InvoiceService invoiceService;

    private User student;
    private User instructor;
    private Course course;
    private Payment payment;

    @BeforeEach
    void setUp() {
        student = new User("Alice Student", "alice@student.com", "hash", "student", "active");
        student.setId(101);

        instructor = new User("Dr. Sarah Chen", "sarah@instructor.com", "hash", "instructor", "active");
        instructor.setId(201);

        course = new Course(instructor, "Enterprise Spring Cloud", "Microservices architecture", CourseStatus.PUBLISHED);
        course.setId(7);

        // Course price ₹1180.00 -> Base ₹1000.00, 18% GST = ₹180.00 (CGST ₹90.00 + SGST ₹90.00)
        payment = new Payment("OLP-INV-100", student, course, new BigDecimal("1180.00"), "INR");
        payment.setId(55);
        payment.setPaymentId("pay_live_77777");
        payment.setInvoiceNumber("INV-202611-ABCDEF");
        payment.setPaymentMethod("UPI - GPay");
        payment.setStatus("success");
        payment.setCreatedAt(java.time.LocalDateTime.now());
    }

    @Test
    @DisplayName("US-PG12: getInvoiceData correctly computes 18% GST and taxable base amount")
    void testGetInvoiceData_Success_CalculatesTaxBreakdown() {
        when(paymentRepository.findByOrderId("OLP-INV-100")).thenReturn(Optional.of(payment));

        InvoiceResponse invoice = invoiceService.getInvoiceData(student, "OLP-INV-100");

        assertNotNull(invoice);
        assertEquals("INV-202611-ABCDEF", invoice.getInvoiceNumber());
        assertEquals("OLP-INV-100", invoice.getOrderId());
        assertEquals("pay_live_77777", invoice.getPaymentId());
        assertEquals(new BigDecimal("1180.00"), invoice.getTotalAmount());
        assertEquals(new BigDecimal("1000.00"), invoice.getBaseAmount());
        assertEquals(new BigDecimal("180.00"), invoice.getGstAmount());
        assertEquals("999293", invoice.getHsnCode());
        assertEquals("24AAACF1234F1Z5", invoice.getGstin());
        assertEquals("Alice Student", invoice.getStudentName());
        assertEquals("Dr. Sarah Chen", invoice.getInstructorName());
    }

    @Test
    @DisplayName("US-PG12: generateInvoiceHtml outputs complete styled HTML receipt with tax breakdown")
    void testGenerateInvoiceHtml_ContainsGstDetailsAndStudentInfo() {
        when(paymentRepository.findByOrderId("OLP-INV-100")).thenReturn(Optional.of(payment));

        String html = invoiceService.generateInvoiceHtml(student, "OLP-INV-100");

        assertNotNull(html);
        assertTrue(html.contains("<!DOCTYPE html>"));
        assertTrue(html.contains("Tax Invoice"));
        assertTrue(html.contains("INV-202611-ABCDEF"));
        assertTrue(html.contains("24AAACF1234F1Z5")); // GSTIN
        assertTrue(html.contains("999293")); // HSN Code
        assertTrue(html.contains("Alice Student"));
        assertTrue(html.contains("Dr. Sarah Chen"));
        assertTrue(html.contains("CGST:"));
        assertTrue(html.contains("SGST:"));
        assertTrue(html.contains("₹1180.00"));
        assertTrue(html.contains("downloadReceiptFile"));
        assertTrue(html.contains("YOUR COURSE RECEIPT"));
        assertTrue(html.contains("print-color-adjust:exact"));
        assertTrue(html.contains("<style>"));
        assertFalse(html.contains("rel=\"stylesheet\""));
    }

    @Test
    @DisplayName("US-PG12: Non-existent order reference throws ResourceNotFoundException")
    void testGetInvoiceData_NotFound_ThrowsException() {
        when(paymentRepository.findByOrderId("UNKNOWN")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> invoiceService.getInvoiceData(student, "UNKNOWN"));
    }

    @Test
    @DisplayName("US-PG12: Null requester attempting to view invoice throws AccessDeniedException")
    void testGetInvoiceData_NullRequester_ThrowsAccessDeniedException() {
        when(paymentRepository.findByOrderId("OLP-INV-100")).thenReturn(Optional.of(payment));

        assertThrows(AccessDeniedException.class, () -> invoiceService.getInvoiceData(null, "OLP-INV-100"));
    }

    @Test
    @DisplayName("US-PG12: Unauthorized student attempting to view another student's invoice throws AccessDeniedException")
    void testGetInvoiceData_UnauthorizedStudent_ThrowsAccessDeniedException() {
        User otherStudent = new User("Bob Hacker", "bob@example.com", "hash", "student", "active");
        otherStudent.setId(999);

        when(paymentRepository.findByOrderId("OLP-INV-100")).thenReturn(Optional.of(payment));

        assertThrows(AccessDeniedException.class, () -> invoiceService.getInvoiceData(otherStudent, "OLP-INV-100"));
    }

    @Test
    @DisplayName("US-PG12: Course instructor can view invoice for their course purchase")
    void testGetInvoiceData_CourseInstructor_Allowed() {
        when(paymentRepository.findByOrderId("OLP-INV-100")).thenReturn(Optional.of(payment));

        InvoiceResponse response = invoiceService.getInvoiceData(instructor, "OLP-INV-100");

        assertNotNull(response);
        assertEquals("INV-202611-ABCDEF", response.getInvoiceNumber());
    }

    @Test
    @DisplayName("US-PG12: ₹500 purchase using ₹200 wallet credit produces a ₹500 invoice total")
    void testInvoice_WithWalletPayment_ProducesFullCourseValueInvoice() {
        Payment walletPayment = new Payment("OLP-WAL-INV", student, course, new BigDecimal("300.00"), "INR");
        walletPayment.setWalletAmountUsed(new BigDecimal("200.00")); // Total 500
        walletPayment.setInvoiceNumber("INV-202611-WALLET500");
        walletPayment.setStatus("success");

        when(paymentRepository.findByOrderId("OLP-WAL-INV")).thenReturn(Optional.of(walletPayment));

        InvoiceResponse response = invoiceService.getInvoiceData(student, "OLP-WAL-INV");

        assertNotNull(response);
        assertEquals(new BigDecimal("500.00"), response.getTotalAmount());
        assertEquals(new BigDecimal("423.73"), response.getBaseAmount()); // 500 / 1.18 = 423.73
        assertEquals(new BigDecimal("76.27"), response.getGstAmount()); // 500 - 423.73 = 76.27
    }
}
