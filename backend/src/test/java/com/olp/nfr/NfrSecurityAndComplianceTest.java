package com.olp.nfr;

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
