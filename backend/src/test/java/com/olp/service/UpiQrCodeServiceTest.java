package com.olp.service;

import com.olp.dto.UpiQrResponse;
import com.olp.entity.Course;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UpiQrCodeServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    private UpiQrCodeService upiQrCodeService;
    private Payment testPayment;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        upiQrCodeService = new UpiQrCodeService(paymentRepository);

        Course course = new Course();
        course.setTitle("Full Stack Cloud Engineering");

        testPayment = new Payment();
        testPayment.setOrderId("OLP-ORDER-999");
        testPayment.setAmount(new BigDecimal("4999.00"));
        testPayment.setCourse(course);
        testPayment.setCreatedAt(java.time.LocalDateTime.now());
    }

    @Test
    void testGenerateScanAndPayPortalHtml_DefaultFrontendUrl() {
        when(paymentRepository.findByOrderId("OLP-ORDER-999")).thenReturn(Optional.of(testPayment));

        String html = upiQrCodeService.generateScanAndPayPortalHtml("OLP-ORDER-999");

        assertNotNull(html);
        assertTrue(html.contains("window.location.href = 'http://localhost:3000/#dashboard'"));
    }

    @Test
    void testGenerateScanAndPayPortalHtml_CustomFrontendUrlWithTrailingSlash() {
        when(paymentRepository.findByOrderId("OLP-ORDER-999")).thenReturn(Optional.of(testPayment));

        upiQrCodeService.setFrontendUrl("https://learn.production.com/");
        String html = upiQrCodeService.generateScanAndPayPortalHtml("OLP-ORDER-999");

        assertNotNull(html);
        assertTrue(html.contains("window.location.href = 'https://learn.production.com/#dashboard'"));
        assertFalse(html.contains("http://localhost:3000/#dashboard"));
    }

    @Test
    void testGenerateUpiQr_PngBytesAndOwnershipAuthorization() {
        assertThrows(ResourceNotFoundException.class, () -> upiQrCodeService.generateUpiQr("MISSING"));

        User owner = new User("Alice", "alice@olp.com", "pw", "student", "active");
        owner.setId(10);
        testPayment.setStudent(owner);
        testPayment.setCurrency("INR");
        when(paymentRepository.findByOrderId("OLP-ORDER-999")).thenReturn(Optional.of(testPayment));

        UpiQrResponse qr = upiQrCodeService.generateUpiQr("OLP-ORDER-999");
        assertEquals("OLP-ORDER-999", qr.getOrderId());
        assertTrue(qr.getUpiUri().startsWith("upi://pay?pa=olp-demo%40invalid"));
        assertTrue(qr.getQrBase64().startsWith("data:image/png;base64,"));
        assertEquals(new BigDecimal("4999.00"), qr.getAmount());
        assertEquals("INR", qr.getCurrency());
        assertEquals("olp-demo@invalid", qr.getPayeeVpa());
        assertEquals("Online Learning Platform", qr.getPayeeName());
        assertNotNull(qr.getExpiresAt());

        byte[] png = upiQrCodeService.getQrPngBytes("OLP-ORDER-999");
        assertTrue(png.length > 50);
        assertEquals((byte) 0x89, png[0]);
        assertEquals((byte) 'P', png[1]);

        // Different student blocked; owner by ID, email, or admin allowed
        User other = new User("Bob", "bob@olp.com", "pw", "student", "active");
        other.setId(99);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(other, "pw", List.of(new SimpleGrantedAuthority("ROLE_student"))));
        assertThrows(AccessDeniedException.class, () -> upiQrCodeService.generateUpiQr("OLP-ORDER-999"));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("bob@olp.com", "pw", List.of()));
        assertThrows(AccessDeniedException.class, () -> upiQrCodeService.generateUpiQr("OLP-ORDER-999"));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(owner, "pw", List.of()));
        assertNotNull(upiQrCodeService.generateUpiQr("OLP-ORDER-999"));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(other, "pw", List.of(new SimpleGrantedAuthority("ROLE_admin"))));
        assertNotNull(upiQrCodeService.generateUpiQr("OLP-ORDER-999"));
        SecurityContextHolder.clearContext();
    }
}
