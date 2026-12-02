package com.olp.controller;

import com.olp.dto.CreatePaymentOrderRequest;
import com.olp.dto.PaymentOrderResponse;
import com.olp.dto.PaymentTransactionResponse;
import com.olp.entity.User;
import com.olp.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests for PaymentController based on User Stories:
 * - US-PG01: Process student payments for course purchases
 * - US-PG02: Support multiple payment options (UPI, Card, Wallet)
 * - US-PG03: Real-time payment confirmation and status querying
 * - US-PG04: Atomic enrollment verification endpoint
 */
@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    @Mock
    private PaymentService paymentService;

    @InjectMocks
    private PaymentController paymentController;

    private User student;
    private User admin;

    @BeforeEach
    void setUp() {
        student = new User("Alice", "alice@student.com", "hash", "student", "active");
        student.setId(101);

        admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);
    }

    @Test
    @DisplayName("US-PG01: POST /api/payments/create-order returns 200 with order details")
    void testCreateOrder_Returns200WithOrderResponse() {
        CreatePaymentOrderRequest request = new CreatePaymentOrderRequest(1, new BigDecimal("499.00"), "INR");
        PaymentOrderResponse expected = new PaymentOrderResponse(
                "OLP-ABC123XYZ", new BigDecimal("499.00"), 49900L, "INR",
                1, "Java Spring Bootcamp", null, "Alice", "alice@student.com"
        );

        when(paymentService.createPaymentOrder(eq(student), any(CreatePaymentOrderRequest.class))).thenReturn(expected);

        ResponseEntity<PaymentOrderResponse> response = paymentController.createOrder(student, request);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("OLP-ABC123XYZ", response.getBody().getOrderId());
        assertEquals(new BigDecimal("499.00"), response.getBody().getAmount());
    }

    private PaymentTransactionResponse buildMockTransactionResponse(String orderId, String paymentId, String status) {
        PaymentTransactionResponse resp = new PaymentTransactionResponse();
        resp.setId(1);
        resp.setOrderId(orderId);
        resp.setPaymentId(paymentId);
        resp.setCourseId(1);
        resp.setCourseTitle("Java Spring Bootcamp");
        resp.setStudentId(101);
        resp.setStudentName("Alice");
        resp.setStudentEmail("alice@student.com");
        resp.setAmount(new BigDecimal("499.00"));
        resp.setCurrency("INR");
        resp.setPaymentMethod("UPI - GPay");
        resp.setStatus(status);
        resp.setInvoiceNumber("INV-2026-001");
        return resp;
    }

    @Test
    @DisplayName("US-PG03 & US-PG04: POST /api/payments/confirm/{orderId} confirms payment and returns transaction")
    void testConfirmPayment_Returns200WithTransactionResponse() {
        PaymentTransactionResponse expected = buildMockTransactionResponse("OLP-ORD-1", "TXN-12345", "success");

        when(paymentService.confirmPayment("OLP-ORD-1")).thenReturn(expected);

        ResponseEntity<PaymentTransactionResponse> response = paymentController.confirmPayment("OLP-ORD-1");

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("success", response.getBody().getStatus());
        assertEquals("TXN-12345", response.getBody().getPaymentId());
    }

    @Test
    @DisplayName("US-PG04 & US-S07: POST /api/payments/verify delegates to confirm payment")
    void testVerifyPayment_DelegatesToConfirmPayment() {
        PaymentTransactionResponse expected = buildMockTransactionResponse("OLP-ORD-VERIFY", "TXN-99999", "success");

        when(paymentService.confirmPayment("OLP-ORD-VERIFY")).thenReturn(expected);

        ResponseEntity<PaymentTransactionResponse> response = paymentController.verifyPayment(
                student, Map.of("orderId", "OLP-ORD-VERIFY", "paymentId", "pay_123")
        );

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("OLP-ORD-VERIFY", response.getBody().getOrderId());
        verify(paymentService).confirmPayment("OLP-ORD-VERIFY");
    }

    @Test
    @DisplayName("US-PG04: POST /api/payments/fail/{orderId} marks order failed and prevents enrollment")
    void testFailPayment_Returns200WithFailedStatus() {
        PaymentTransactionResponse expected = buildMockTransactionResponse("OLP-ORD-FAIL", null, "failed");

        when(paymentService.failPayment("OLP-ORD-FAIL")).thenReturn(expected);

        ResponseEntity<PaymentTransactionResponse> response = paymentController.failPayment("OLP-ORD-FAIL");

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("failed", response.getBody().getStatus());
    }

    @Test
    @DisplayName("US-PG03: GET /api/payments/status/{orderId} returns real-time status")
    void testGetOrderStatus_ReturnsStatusMap() {
        Map<String, Object> statusMap = Map.of(
                "orderId", "OLP-123",
                "status", "success",
                "amount", new BigDecimal("499.00"),
                "courseTitle", "Java Spring Bootcamp"
        );

        when(paymentService.getOrderStatus("OLP-123")).thenReturn(statusMap);

        ResponseEntity<Map<String, Object>> response = paymentController.getOrderStatus("OLP-123");

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("success", response.getBody().get("status"));
        assertEquals("OLP-123", response.getBody().get("orderId"));
    }

    @Test
    @DisplayName("US-PG01: GET /api/payments/my-transactions returns student purchase history")
    void testGetMyTransactions_ReturnsList() {
        PaymentTransactionResponse tx = buildMockTransactionResponse("OLP-1", "TXN-1", "success");

        when(paymentService.getStudentTransactions(student)).thenReturn(List.of(tx));

        ResponseEntity<List<PaymentTransactionResponse>> response = paymentController.getMyTransactions(student);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, response.getBody().size());
        assertEquals("OLP-1", response.getBody().get(0).getOrderId());
    }

    @Test
    @DisplayName("US-PG12: GET /api/payments/admin/all returns all platform transactions for admin")
    void testGetAllTransactions_Admin_ReturnsList() {
        PaymentTransactionResponse tx = buildMockTransactionResponse("OLP-ADMIN-1", "TXN-ADMIN-1", "success");

        when(paymentService.getAllTransactions(admin)).thenReturn(List.of(tx));

        ResponseEntity<List<PaymentTransactionResponse>> response = paymentController.getAllTransactions(admin);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, response.getBody().size());
        assertEquals("OLP-ADMIN-1", response.getBody().get(0).getOrderId());
    }
}
