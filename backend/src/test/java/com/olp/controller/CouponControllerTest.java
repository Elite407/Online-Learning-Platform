package com.olp.controller;

import com.olp.entity.Coupon;
import com.olp.entity.User;
import com.olp.service.CouponService;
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
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests for CouponController (FR-A25).
 */
@ExtendWith(MockitoExtension.class)
class CouponControllerTest {

    @Mock
    private CouponService couponService;

    @InjectMocks
    private CouponController couponController;

    private User student;
    private User admin;
    private Coupon coupon;

    @BeforeEach
    void setUp() {
        student = new User("Alice", "alice@example.com", "hash", "student", "active");
        student.setId(101);

        admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);

        coupon = new Coupon("SAVE20", new BigDecimal("20.00"), new BigDecimal("100.00"),
                BigDecimal.ZERO, LocalDateTime.now().plusDays(7), 100);
        coupon.setId(1);
    }

    @Test
    @DisplayName("POST /api/payments/coupons/apply evaluates coupon discount details")
    void testApplyCoupon_Success() {
        Map<String, Object> payload = Map.of("code", "SAVE20", "orderAmount", 500);
        Map<String, Object> discountResult = Map.of("discountAmount", new BigDecimal("100.00"), "couponCode", "SAVE20");

        when(couponService.validateAndApply(eq("SAVE20"), eq(new BigDecimal("500")), eq(student)))
                .thenReturn(discountResult);

        ResponseEntity<Map<String, Object>> response = couponController.applyCoupon(student, payload);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("SAVE20", response.getBody().get("couponCode"));
        assertEquals(new BigDecimal("100.00"), response.getBody().get("discountAmount"));
    }

    @Test
    @DisplayName("GET /api/payments/coupons/active returns all currently active promotional coupons")
    void testGetActiveCoupons_Success() {
        when(couponService.getActiveCoupons()).thenReturn(List.of(coupon));

        ResponseEntity<List<Coupon>> response = couponController.getActiveCoupons();

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, response.getBody().size());
        assertEquals("SAVE20", response.getBody().get(0).getCode());
    }

    @Test
    @DisplayName("GET /api/payments/coupons/admin/all returns all campaign coupons for admin")
    void testGetAllCoupons_Admin() {
        when(couponService.getAllCoupons(admin)).thenReturn(List.of(coupon));

        ResponseEntity<List<Coupon>> response = couponController.getAllCoupons(admin);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, response.getBody().size());
    }

    @Test
    @DisplayName("POST /api/payments/coupons/create creates new campaign coupon")
    void testCreateCoupon_Success() {
        when(couponService.createCoupon(eq(admin), any(Coupon.class))).thenReturn(coupon);

        ResponseEntity<Coupon> response = couponController.createCoupon(admin, coupon);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("SAVE20", response.getBody().getCode());
    }
}
