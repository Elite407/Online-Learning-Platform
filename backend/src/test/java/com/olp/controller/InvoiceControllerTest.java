package com.olp.controller;

import com.olp.dto.InvoiceResponse;
import com.olp.entity.User;
import com.olp.service.InvoiceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests for InvoiceController (NFR-23, NFR-33).
 */
@ExtendWith(MockitoExtension.class)
class InvoiceControllerTest {

    @Mock
    private InvoiceService invoiceService;

    @InjectMocks
    private InvoiceController invoiceController;

    private User student;
    private InvoiceResponse invoiceData;

    @BeforeEach
    void setUp() {
        student = new User("Alice", "alice@example.com", "hash", "student", "active");
        student.setId(101);

        invoiceData = new InvoiceResponse(
                "INV-202611-001", "OLP-12345", "TXN-12345",
                101, "Alice", "alice@example.com",
                1, "Java Spring Bootcamp", "Dr. Sarah Chen",
                new BigDecimal("422.88"), new BigDecimal("76.12"), new BigDecimal("499.00"),
                "INR", "UPI", LocalDateTime.now()
        );
    }

    @Test
    @DisplayName("GET /api/payments/invoices/{orderId}/print returns printable HTML")
    void testGetPrintableInvoice_Html() {
        when(invoiceService.generateInvoiceHtml(eq(student), eq("OLP-12345"))).thenReturn("<html>Receipt</html>");

        ResponseEntity<String> response = invoiceController.getPrintableInvoice(student, "OLP-12345");

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("<html>Receipt</html>", response.getBody());
    }

    @Test
    @DisplayName("GET /api/payments/invoices/{orderId} (JSON) returns structured invoice metadata")
    void testGetInvoiceData_Json() {
        when(invoiceService.getInvoiceData(eq(student), eq("OLP-12345"))).thenReturn(invoiceData);

        ResponseEntity<InvoiceResponse> response = invoiceController.getInvoice(student, "OLP-12345");

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("INV-202611-001", response.getBody().getInvoiceNumber());
        assertEquals(new BigDecimal("499.00"), response.getBody().getTotalAmount());
    }

    @Test
    @DisplayName("GET /api/payments/invoices/{orderId} (HTML direct) returns styled HTML")
    void testGetInvoiceHtmlDirect_Html() {
        when(invoiceService.generateInvoiceHtml(eq(student), eq("OLP-12345"))).thenReturn("<html>Receipt</html>");

        ResponseEntity<String> response = invoiceController.getInvoiceHtmlDirect(student, "OLP-12345");

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("<html>Receipt</html>", response.getBody());
    }

    @Test
    @DisplayName("GET /api/payments/invoices/{orderId}/download returns file attachment byte array")
    void testDownloadInvoice_HtmlAttachment() {
        when(invoiceService.generateInvoiceHtml(eq(student), eq("OLP-12345"))).thenReturn("<html>Receipt</html>");
        when(invoiceService.getInvoiceData(eq(student), eq("OLP-12345"))).thenReturn(invoiceData);

        ResponseEntity<byte[]> response = invoiceController.downloadInvoice(student, "OLP-12345");

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertTrue(response.getHeaders().getFirst("Content-Disposition").contains("attachment"));
        assertTrue(response.getHeaders().getFirst("Content-Disposition").contains("INV-202611-001"));
        assertNotNull(response.getBody());
        assertTrue(response.getBody().length > 0);
    }
}
