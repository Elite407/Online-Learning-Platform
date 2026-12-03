package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.InstructorProfile;
import com.olp.entity.User;
import com.olp.exception.AccountStatusException;
import com.olp.exception.DuplicateEmailException;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.InstructorProfileRepository;
import com.olp.repository.UserRepository;
import com.olp.security.JwtUtil;
import com.olp.security.UserSecurityIdentityCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private InstructorProfileRepository instructorProfileRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtUtil jwtUtil;
    @Mock private TokenBlacklistService tokenBlacklistService;
    @Mock private EmailService emailService;
    @Mock private GoogleLoginIdentity googleIdentity;
    @Mock private UserSecurityIdentityCache userCache;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userRepository, instructorProfileRepository, passwordEncoder,
                jwtUtil, tokenBlacklistService, emailService);
        ReflectionTestUtils.setField(authService, "googleIdentity", googleIdentity);
        ReflectionTestUtils.setField(authService, "userCache", userCache);
    }

    @Test
    void register_coversDuplicateEmailAdminRejectionInstructorProfileAndPhoneNormalization() {
        RegisterRequest dupReq = new RegisterRequest();
        dupReq.setName("Al");
        dupReq.setEmail("dup@olp.com");
        dupReq.setPassword("Pass1234!");
        dupReq.setRole("student");
        when(userRepository.existsByEmail("dup@olp.com")).thenReturn(true);
        assertThrows(DuplicateEmailException.class, () -> authService.register(dupReq));

        RegisterRequest adminReq = new RegisterRequest();
        adminReq.setName("Root");
        adminReq.setEmail("root@olp.com");
        adminReq.setPassword("Pass1234!");
        adminReq.setRole("ADMIN");
        when(userRepository.existsByEmail("root@olp.com")).thenReturn(false);
        assertThrows(IllegalArgumentException.class, () -> authService.register(adminReq));

        RegisterRequest dupPhoneReq = new RegisterRequest();
        dupPhoneReq.setName("Stu");
        dupPhoneReq.setEmail("stu@olp.com");
        dupPhoneReq.setPassword("Pass1234!");
        dupPhoneReq.setRole("student");
        dupPhoneReq.setPhoneNumber("+91 98765-43210");
        when(userRepository.existsByEmail("stu@olp.com")).thenReturn(false);
        when(passwordEncoder.encode("Pass1234!")).thenReturn("hashed");
        when(userRepository.existsByPhoneNumber("+919876543210")).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> authService.register(dupPhoneReq));

        RegisterRequest instReq = new RegisterRequest();
        instReq.setName("Dr. Grace");
        instReq.setEmail(" Grace@OLP.com ");
        instReq.setPassword("Pass1234!");
        instReq.setRole("INSTRUCTOR");
        instReq.setQualification("PhD CS");
        instReq.setExpertise("Compilers");
        instReq.setPhoneNumber("+919876500001");
        authService.setPublicApiUrl("https://api.olp.test///");

        when(userRepository.existsByEmail(" Grace@OLP.com ")).thenReturn(false);
        when(userRepository.existsByPhoneNumber("+919876500001")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(42);
            return u;
        });
        when(jwtUtil.generateToken(42, "VERIFY_EMAIL")).thenReturn("ver-tok");
        when(jwtUtil.generateToken(42, "instructor")).thenReturn("auth-tok");

        AuthResponse res = authService.register(instReq);
        assertEquals("auth-tok", res.getToken());
        assertEquals("https://api.olp.test/api/auth/verify-email?token=ver-tok", res.getVerificationLink());
        assertEquals("pending", res.getUser().getAccountStatus());
        assertTrue(res.getMessage().contains("awaiting administrator approval"));
        verify(instructorProfileRepository).save(any(InstructorProfile.class));
    }

    @Test
    void verifyEmailAndGetCurrentUser_validateTokensAndReturnUserInfo() {
        assertThrows(InvalidCredentialsException.class, () -> authService.verifyEmail(null));
        when(jwtUtil.validateToken("bad")).thenReturn(false);
        assertThrows(InvalidCredentialsException.class, () -> authService.verifyEmail("bad"));

        when(jwtUtil.validateToken("wrong-purpose")).thenReturn(true);
        when(jwtUtil.getPurposeFromToken("wrong-purpose")).thenReturn("ACCESS");
        assertThrows(InvalidCredentialsException.class, () -> authService.verifyEmail("wrong-purpose"));

        when(jwtUtil.validateToken("ok")).thenReturn(true);
        when(jwtUtil.getPurposeFromToken("ok")).thenReturn("VERIFY_EMAIL");
        when(jwtUtil.getUserIdFromToken("ok")).thenReturn(10);
        when(userRepository.findById(10)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> authService.verifyEmail("ok"));

        User inst = new User("Inst", "i@olp.com", "pw", "instructor", "pending");
        inst.setId(10);
        when(userRepository.findById(10)).thenReturn(Optional.of(inst));
        ApiResponse ok = authService.verifyEmail("ok");
        assertTrue(ok.isSuccess());

        UserResponse me = authService.getCurrentUser(inst);
        assertEquals(10, me.getId());
        assertEquals("i@olp.com", me.getEmail());
        assertEquals("instructor", me.getRole());
        assertEquals("pending", me.getAccountStatus());
    }

    @Test
    void loginOrRegisterWithGoogle_coversStatusChecksAndAutoProvisioning() {
        GoogleAuthRequest req = new GoogleAuthRequest();
        when(googleIdentity.verify(req)).thenReturn(new GoogleLoginIdentity.Identity("g@olp.com", "G User"));

        for (String badStatus : new String[]{"deleted", "pending", "suspended", "rejected", "archived"}) {
            User existing = new User("G User", "g@olp.com", "pw", "student", badStatus);
            existing.setId(5);
            when(userRepository.findByEmail("g@olp.com")).thenReturn(Optional.of(existing));
            assertThrows(AccountStatusException.class, () -> authService.loginOrRegisterWithGoogle(req));
        }

        // Auto-provision when email not found
        when(userRepository.findByEmail("g@olp.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("rand-hash");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(88);
            return u;
        });
        when(jwtUtil.generateToken(88, "student")).thenReturn("g-jwt");

        AuthResponse provisioned = authService.loginOrRegisterWithGoogle(req);
        assertEquals("g-jwt", provisioned.getToken());
        assertEquals("student", provisioned.getUser().getRole());

        // Missing googleIdentity fails safely
        ReflectionTestUtils.setField(authService, "googleIdentity", null);
        assertThrows(InvalidCredentialsException.class, () -> authService.loginOrRegisterWithGoogle(req));
    }

    @Test
    void forgotResetPasswordAndLogoutRequestBranches() {
        User deleted = new User("Del", "del@olp.com", "pw", "student", "deleted");
        when(userRepository.findByEmail("del@olp.com")).thenReturn(Optional.of(deleted));
        assertThrows(AccountStatusException.class, () -> authService.forgotPassword(new ForgotPasswordRequest("del@olp.com")));

        User active = new User("Ok", "ok@olp.com", "pw", "student", "active");
        active.setId(15);
        when(userRepository.findByEmail("ok@olp.com")).thenReturn(Optional.of(active));
        when(jwtUtil.generatePasswordResetToken(15, 900_000L)).thenReturn("rst-tok");
        authService.setPublicApiUrl("");

        Map<String, String> fp = authService.forgotPassword(new ForgotPasswordRequest("OK@olp.com"));
        assertEquals("http://localhost:8080/api/auth/password-reset/confirm?token=rst-tok", fp.get("resetLink"));
        verify(emailService).sendPasswordResetLinkEmail("ok@olp.com", "Ok", fp.get("resetLink"), 15);

        // Reset password invalidations & blacklist + userCache eviction
        ResetPasswordTokenRequest resetReq = new ResetPasswordTokenRequest();
        resetReq.setToken("rst-tok");
        resetReq.setNewPassword("NewPass123!");
        resetReq.setConfirmPassword("NewPass123!");

        when(jwtUtil.validatePasswordResetToken("rst-tok")).thenReturn(true);
        when(tokenBlacklistService.isTokenBlacklisted("rst-tok")).thenReturn(false);
        when(jwtUtil.getUserIdFromToken("rst-tok")).thenReturn(15);
        when(userRepository.findById(15)).thenReturn(Optional.of(active));
        when(passwordEncoder.encode("NewPass123!")).thenReturn("newHash");

        Map<String, String> resetRes = authService.resetPasswordWithToken(resetReq);
        assertTrue(resetRes.get("message").contains("successfully reset"));
        verify(userCache).invalidate(15);
        verify(tokenBlacklistService).blacklistToken("rst-tok");
        verify(tokenBlacklistService).revokeAllUserTokens(15);

        // Logout request overload
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer my-jwt");
        authService.logout(req);
        verify(tokenBlacklistService).blacklistToken("my-jwt");
    }
}
