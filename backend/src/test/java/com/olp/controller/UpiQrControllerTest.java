package com.olp.controller;

import com.olp.dto.UpiQrResponse;
import com.olp.service.UpiQrCodeService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for UpiQrController (FR-PG01, FR-PG03).
 */
@ExtendWith(MockitoExtension.class)
class UpiQrControllerTest {

    @Mock
    private UpiQrCodeService upiQrCodeService;

    @InjectMocks
    private UpiQrController upiQrController;

    @Test
    @DisplayName("GET /api/payments/upi-qr/{orderId} returns QR payload details")
    void testGetUpiQrDetails_Success() {
        UpiQrResponse qrResponse = new UpiQrResponse(
                "OLP-QR-123", "upi://pay?pa=olp@upi&am=499.00",
                "data:image/png;base64,iVBOR...", new BigDecimal("499.00"),
                "INR", "focotech@icici", "Focotech Online Learning",
                java.time.LocalDateTime.now().plusMinutes(15)
        );

        when(upiQrCodeService.generateUpiQr("OLP-QR-123")).thenReturn(qrResponse);

        ResponseEntity<UpiQrResponse> response = upiQrController.getUpiQrDetails("OLP-QR-123");

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("OLP-QR-123", response.getBody().getOrderId());
        assertEquals(new BigDecimal("499.00"), response.getBody().getAmount());
    }

    @Test
    @DisplayName("GET /api/payments/upi-qr/{orderId}/image returns PNG image stream")
    void testGetQrImage_ReturnsPngBytes() {
        byte[] mockBytes = new byte[]{1, 2, 3, 4};
        when(upiQrCodeService.getQrPngBytes("OLP-QR-123")).thenReturn(mockBytes);

        ResponseEntity<byte[]> response = upiQrController.getQrImage("OLP-QR-123");

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertTrue(response.getHeaders().getFirst("Content-Disposition").contains("upi-qr-OLP-QR-123.png"));
        assertArrayEquals(mockBytes, response.getBody());
    }

    @Test
    @DisplayName("GET /api/payments/upi-qr/{orderId}/portal returns interactive HTML portal")
    void testGetScanAndPayPortal_ReturnsHtml() {
        when(upiQrCodeService.generateScanAndPayPortalHtml("OLP-QR-123")).thenReturn("<html>Scan & Pay</html>");

        ResponseEntity<String> response = upiQrController.getScanAndPayPortal("OLP-QR-123");

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("<html>Scan & Pay</html>", response.getBody());
    }
}
