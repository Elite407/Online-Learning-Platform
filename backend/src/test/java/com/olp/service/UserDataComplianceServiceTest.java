package com.olp.service;

import com.olp.dto.SelfServiceDataExportResponse;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.repository.EnrollmentRepository;
import com.olp.repository.PaymentRepository;
import com.olp.repository.UserRepository;
import com.olp.security.UserSecurityIdentityCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserDataComplianceServiceTest {

    private UserRepository userRepository;
    private EnrollmentRepository enrollmentRepository;
    private PaymentRepository paymentRepository;
    private PasswordEncoder passwordEncoder;
    private TokenBlacklistService tokenBlacklistService;
    private UserSecurityIdentityCache identityCache;
    private UserDataComplianceService service;
    private User user;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        enrollmentRepository = mock(EnrollmentRepository.class);
        paymentRepository = mock(PaymentRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        tokenBlacklistService = mock(TokenBlacklistService.class);
        identityCache = mock(UserSecurityIdentityCache.class);

        service = new UserDataComplianceService(
                userRepository, enrollmentRepository, paymentRepository,
                passwordEncoder, tokenBlacklistService, identityCache, null);

        user = new User("Priya Nair", "priya@example.com", passwordEncoder.encode("Secret123!"), "student");
        user.setId(42);
        user.setPhoneNumber("+919876543210");
    }

    @Test
    void exportUserData_returnsProfileEnrollmentsAndPaymentsWithoutSecrets() {
        when(userRepository.findById(42)).thenReturn(Optional.of(user));
        when(enrollmentRepository.findByStudentId(42)).thenReturn(List.of());
        when(paymentRepository.findByStudentIdOrderByCreatedAtDesc(42)).thenReturn(List.of());

        SelfServiceDataExportResponse export = service.exportUserData(user);

        assertNotNull(export.getExportedAt());
        assertEquals("Priya Nair", export.getProfile().get("name"));
        assertEquals("priya@example.com", export.getProfile().get("email"));
        assertFalse(export.getProfile().containsKey("passwordHash"));
    }

    @Test
    void eraseUserAccount_rejectsWrongPassword() {
        when(userRepository.findById(42)).thenReturn(Optional.of(user));
        assertThrows(InvalidCredentialsException.class,
                () -> service.eraseUserAccount(user, "WrongPass", "Bearer tok123"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void eraseUserAccount_anonymizesPiiAndRevokesTokenAndCache() {
        when(userRepository.findById(42)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        Map<String, Object> result = service.eraseUserAccount(user, "Secret123!", "Bearer jwt-token-abc");

        assertEquals("ERASED", result.get("status"));
        assertEquals("Deleted User #42", user.getName());
        assertTrue(user.getEmail().endsWith("@anonymized.local"));
        assertNull(user.getPhoneNumber());
        assertEquals("suspended", user.getAccountStatus());
        verify(tokenBlacklistService).blacklistToken(eq("jwt-token-abc"));
        verify(identityCache).invalidate(42);
    }
}
