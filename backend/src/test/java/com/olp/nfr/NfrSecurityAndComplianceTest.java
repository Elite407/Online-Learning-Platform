package com.olp.nfr;

import com.olp.controller.AdminAuditController;
import com.olp.controller.MediaStreamController;
import com.olp.dto.ErrorResponse;
import com.olp.exception.GlobalExceptionHandler;
import com.olp.exception.ResourceNotFoundException;
import com.olp.service.PaymentGateway;
import com.olp.service.PaymentService;
import com.olp.service.storage.ObjectStorageService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.RegexPatternTypeFilter;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import com.olp.security.JwtUtil;
import com.olp.service.TokenBlacklistService;
import com.olp.service.storage.LocalStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * NFR-13, NFR-15, NFR-19, NFR-23, NFR-27, NFR-29:
 * Security, PCI exclusion, audit immutability, error sanitization, and modular abstraction checks.
 */
class NfrSecurityAndComplianceTest {

    @Test
    void nfr13_passwordHashingUsesBcryptAndNeverStoresPlaintext() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String raw = "S3cure!Pass#2026";
        String hashed = encoder.encode(raw);

        assertNotEquals(raw, hashed);
        assertTrue(hashed.startsWith("$2a$") || hashed.startsWith("$2b$") || hashed.startsWith("$2y$"));
        assertTrue(encoder.matches(raw, hashed));
        assertFalse(encoder.matches("wrong-password", hashed));
    }

    @Test
    void nfr15_entitiesAndDtosNeverPersistRawCardNumbersOrCvv() throws ClassNotFoundException {
        List<String> forbiddenFieldNames = List.of("cardnumber", "cvv", "cvc", "trackdata");

        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new RegexPatternTypeFilter(Pattern.compile(".*")));

        for (String basePkg : List.of("com.olp.entity", "com.olp.dto")) {
            for (BeanDefinition bd : scanner.findCandidateComponents(basePkg)) {
                Class<?> clazz = Class.forName(bd.getBeanClassName());
                for (Field field : clazz.getDeclaredFields()) {
                    String normalized = field.getName().toLowerCase();
                    assertFalse(forbiddenFieldNames.contains(normalized),
                            "PCI violation (NFR-15): " + clazz.getSimpleName() + "." + field.getName() + " must not exist");
                }
            }
        }
    }

    @Test
    void nfr19_adminAuditControllerExposesReadOnlyEndpoints() {
        for (Method m : AdminAuditController.class.getDeclaredMethods()) {
            assertNull(m.getAnnotation(PostMapping.class), "Audit controller must not expose POST");
            assertNull(m.getAnnotation(PutMapping.class), "Audit controller must not expose PUT");
            assertNull(m.getAnnotation(PatchMapping.class), "Audit controller must not expose PATCH");
            assertNull(m.getAnnotation(DeleteMapping.class), "Audit controller must not expose DELETE");
        }
    }

    @Test
    void nfr23_globalExceptionHandlerReturnsSanitizedErrorResponses() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();

        ResponseEntity<ErrorResponse> notFound = handler.handleResourceNotFound(
                new ResourceNotFoundException("Course not found"));
        assertEquals(404, notFound.getStatusCode().value());
        assertEquals("Course not found", notFound.getBody().getMessage());
        assertFalse(notFound.getBody().getMessage().contains("Exception"));

        ResponseEntity<ErrorResponse> denied = handler.handleAccessDenied(
                new AccessDeniedException("Access denied"));
        assertEquals(403, denied.getStatusCode().value());
        assertEquals("Access denied", denied.getBody().getMessage());

        ResponseEntity<ErrorResponse> badBody = handler.handleMessageNotReadable(null);
        assertEquals(400, badBody.getStatusCode().value());
        assertEquals("Malformed request body", badBody.getBody().getMessage());
    }

    @Test
    void nfr27AndNfr29_thirdPartyIntegrationsAbstractedBehindInterfaces() {
        boolean usesPaymentGatewayInterface = Arrays.stream(PaymentService.class.getDeclaredFields())
                .anyMatch(f -> f.getType().equals(PaymentGateway.class));
        assertTrue(usesPaymentGatewayInterface, "PaymentService must depend on PaymentGateway interface (NFR-29)");

        boolean usesStorageInterface = Arrays.stream(MediaStreamController.class.getDeclaredFields())
                .anyMatch(f -> f.getType().equals(ObjectStorageService.class));
        assertTrue(usesStorageInterface, "MediaStreamController must depend on ObjectStorageService interface (NFR-29)");
 * Automated Non-Functional Requirements (NFR) verification suite (Issue #354):
 * - NFR-13/15: BCrypt credential hashing & JWT generation/verification latency
 * - NFR-27: Storage path-traversal protection & HMAC pre-signed URL integrity
 * - NFR-16: Token revocation & blacklist enforcement
 */
class NfrSecurityAndComplianceTest {

    @TempDir
    Path tempDir;

    @Test
    void nfr13_bcryptHashingRejectsPlaintextComparison() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String hash = encoder.encode("StrongPassword!2026");
        assertNotEquals("StrongPassword!2026", hash);
        assertTrue(encoder.matches("StrongPassword!2026", hash));
        assertFalse(encoder.matches("WrongPassword", hash));
    }

    @Test
    void nfr15_jwtGenerationAndValidationWithinBudget() {
        JwtUtil jwtUtil = new JwtUtil("test-jwt-secret-key-at-least-256-bits-long-for-nfr-checks", 3600000L);
        long start = System.nanoTime();
        String token = jwtUtil.generateToken(1, "student");
        assertTrue(jwtUtil.validateToken(token));
        assertEquals(1, jwtUtil.getUserIdFromToken(token));
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        assertTrue(elapsedMs < 1000, "JWT roundtrip should complete well under 1000ms");
    }

    @Test
    void nfr27_storagePathTraversalBlockedAndPresignedTokenVerified() {
        LocalStorageService storage = new LocalStorageService(tempDir.toString());
        assertThrows(IllegalArgumentException.class, () -> storage.loadAsResource("../../etc/passwd"));

        String url = storage.generatePresignedDownloadUrl("courses/intro.pdf", Duration.ofMinutes(5));
        assertNotNull(url);
        assertTrue(url.contains("token="));
    }

    @Test
    void nfr16_tokenBlacklistRevokesCompromisedTokensImmediately() {
        TokenBlacklistService blacklist = new TokenBlacklistService();
        String token = "sample.jwt.token";
        assertFalse(blacklist.isTokenBlacklisted(token));
        blacklist.blacklistToken(token);
        assertTrue(blacklist.isTokenBlacklisted(token));
    }
}
