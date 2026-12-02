package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.TwoFactorToken;
import com.olp.entity.User;
import com.olp.exception.*;
import com.olp.repository.TwoFactorTokenRepository;
import com.olp.repository.UserRepository;
import com.olp.security.JwtUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;

/**
 * Service for OTP-based Authentication and Password Reset.
 *
 * Provides:
 *  1. Password Reset via Email OTP (Forgot Password flow)
 *  2. Passwordless Login via Email OTP (Alternative authentication flow)
 *  3. Password Change via Current Password (Standard authenticated profile flow)
 */
@Service
public class OtpAuthService {

    private static final Logger log = LoggerFactory.getLogger(OtpAuthService.class);

    private static final int OTP_EXPIRY_MINUTES = 10;
    private static final int MAX_ATTEMPTS = 3;

    private static final String PURPOSE_PASSWORD_RESET = "PASSWORD_RESET";
    private static final String PURPOSE_LOGIN = "LOGIN";
    private static final String PURPOSE_REGISTRATION = "REGISTRATION";

    private final TwoFactorTokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final EmailService emailService;
    private final SmsService smsService;
    @Autowired
    private SupabasePhoneAuth supabasePhoneAuth;
    private final TokenBlacklistService tokenBlacklistService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public OtpAuthService(TwoFactorTokenRepository tokenRepository,
                          UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          JwtUtil jwtUtil,
                          EmailService emailService,
                          SmsService smsService,
                          TokenBlacklistService tokenBlacklistService) {
        this.tokenRepository = tokenRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.emailService = emailService;
        this.smsService = smsService != null ? smsService : new SmsService();
        this.tokenBlacklistService = tokenBlacklistService != null ? tokenBlacklistService : new TokenBlacklistService();
    }

    public OtpAuthService(TwoFactorTokenRepository tokenRepository,
                          UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          JwtUtil jwtUtil,
                          EmailService emailService,
                          TokenBlacklistService tokenBlacklistService) {
        this(tokenRepository, userRepository, passwordEncoder, jwtUtil, emailService, new SmsService(), tokenBlacklistService);
    }

    public OtpAuthService(TwoFactorTokenRepository tokenRepository,
                          UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          JwtUtil jwtUtil,
                          EmailService emailService) {
        this(tokenRepository, userRepository, passwordEncoder, jwtUtil, emailService, new SmsService(), new TokenBlacklistService());
    }

    // =========================================================================
    // 0. STUDENT SIGNUP WITH EMAIL OTP VERIFICATION
    // =========================================================================

    @Transactional
    public SendOtpResponse sendRegistrationOtp(RegisterRequest request) {
        String cleanEmail = request.getEmail().toLowerCase().trim();

        if (!isDomainDeliverable(cleanEmail)) {
            throw new IllegalArgumentException("Email does not exist. The domain is invalid or cannot receive emails.");
        }

        java.util.Optional<User> existingUserOpt = userRepository.findByEmail(cleanEmail);
        String normalizedPhone = SmsService.normalizePhoneNumber(request.getPhoneNumber());

        User user;
        if (existingUserOpt.isPresent()) {
            user = existingUserOpt.get();
            if ("active".equalsIgnoreCase(user.getAccountStatus())) {
                throw new DuplicateEmailException("An account with this email already exists");
            }
            requirePendingStudent(user);
            if (normalizedPhone != null) {
                Integer currentUserId = user.getId();
                userRepository.findByPhoneNumber(normalizedPhone)
                        .filter(other -> !other.getId().equals(currentUserId))
                        .ifPresent(other -> {
                            throw new IllegalArgumentException("An account with this mobile number already exists");
                        });
                user.setPhoneNumber(normalizedPhone);
            }
            // Existing pending registration: update info
            user.setName(request.getName().trim());
            user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
            user.setRole("student");
            user = userRepository.save(user);
        } else {
            if (normalizedPhone != null && userRepository.existsByPhoneNumber(normalizedPhone)) {
                throw new IllegalArgumentException("An account with this mobile number already exists");
            }
            // New user registered with 'pending' status until email is verified
            user = new User(
                    request.getName().trim(),
                    cleanEmail,
                    passwordEncoder.encode(request.getPassword()),
                    "student",
                    "pending"
            );
            user.setPhoneNumber(normalizedPhone);
            user = userRepository.save(user);
        }

        // Invalidate previous registration tokens for this user
        requirePendingStudent(user);
        tokenRepository.invalidateAllForUserAndPurpose(user, PURPOSE_REGISTRATION);

        String otpCode = String.format("%06d", secureRandom.nextInt(1_000_000));
        LocalDateTime now = LocalDateTime.now();
        TwoFactorToken token = new TwoFactorToken(
                user,
                otpCode,
                now,
                now.plusMinutes(OTP_EXPIRY_MINUTES),
                PURPOSE_REGISTRATION
        );
        tokenRepository.save(token);

        logOtpDispatch("STUDENT REGISTRATION OTP", cleanEmail);

        // Send real email to recipient's inbox
        emailService.sendOtpEmail(cleanEmail, user.getName(), otpCode, "Student Account Verification", OTP_EXPIRY_MINUTES);

        return new SendOtpResponse(
                "Verification code sent to " + cleanEmail + ". It is valid for " + OTP_EXPIRY_MINUTES + " minutes.",
                maskEmail(cleanEmail)
        );
    }

    @Transactional
    public SendOtpResponse resendRegistrationOtp(String email) {
        String cleanEmail = email.toLowerCase().trim();
        User user = userRepository.findByEmail(cleanEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Email does not exist. No registration found for this email address."));

        if ("active".equalsIgnoreCase(user.getAccountStatus())) {
            throw new IllegalArgumentException("Account is already verified and active. Please log in.");
        }

        requirePendingStudent(user);
        tokenRepository.invalidateAllForUserAndPurpose(user, PURPOSE_REGISTRATION);

        String otpCode = String.format("%06d", secureRandom.nextInt(1_000_000));
        LocalDateTime now = LocalDateTime.now();
        TwoFactorToken token = new TwoFactorToken(
                user,
                otpCode,
                now,
                now.plusMinutes(OTP_EXPIRY_MINUTES),
                PURPOSE_REGISTRATION
        );
        tokenRepository.save(token);

        logOtpDispatch("STUDENT REGISTRATION OTP (RESEND)", cleanEmail);

        emailService.sendOtpEmail(cleanEmail, user.getName(), otpCode, "Student Account Verification", OTP_EXPIRY_MINUTES);

        return new SendOtpResponse(
                "A fresh verification code was sent to your email.",
                maskEmail(cleanEmail)
        );
    }

    @Transactional(noRollbackFor = {OtpInvalidException.class, OtpExpiredException.class})
    public AuthResponse verifyRegistrationOtp(VerifyRegistrationOtpRequest request) {
        String cleanEmail = request.getEmail().toLowerCase().trim();
        User user = userRepository.findByEmail(cleanEmail)
                .orElseThrow(() -> new ResourceNotFoundException("No registration found for this email address"));

        if ("active".equalsIgnoreCase(user.getAccountStatus())) {
            throw new IllegalArgumentException("Account is already verified and active. Please log in.");
        }

        requirePendingStudent(user);
        TwoFactorToken token = tokenRepository.findLatestUnusedByUserAndPurpose(user, PURPOSE_REGISTRATION)
                .orElseThrow(() -> new OtpInvalidException("No active registration verification code found. Please request a new code."));

        if (token.getAttemptCount() >= MAX_ATTEMPTS) {
            throw new TooManyOtpAttemptsException("Maximum OTP verification attempts exceeded. Please request a new verification code.");
        }

        if (token.isExpired()) {
            token.setUsed(true);
            tokenRepository.save(token);
            throw new OtpExpiredException("Your verification code has expired. Please request a new one.");
        }

        token.incrementAttempt();
        if (!token.getOtpCode().equals(request.getOtpCode().trim())) {
            tokenRepository.save(token);
            int remaining = MAX_ATTEMPTS - token.getAttemptCount();
            throw new OtpInvalidException("Invalid verification code. " + remaining + " attempt(s) remaining.");
        }

        token.setUsed(true);
        tokenRepository.save(token);

        // Activate user account
        user.setAccountStatus("active");
        userRepository.save(user);

        log.info("[OTP Auth] Student account successfully verified via email OTP for: {}", cleanEmail);

        // Generate JWT token
        String tokenString = jwtUtil.generateToken(user.getId(), user.getRole());
        UserResponse userResponse = new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole()
        );

        return new AuthResponse("Account successfully verified! Welcome to Focotech.", tokenString, userResponse);
    }

    // =========================================================================
    // 1. PASSWORD RESET VIA EMAIL OTP
    // =========================================================================

    @Transactional
    public SendOtpResponse sendPasswordResetOtp(String email) {
        String cleanEmail = email.toLowerCase().trim();

        if (!isDomainDeliverable(cleanEmail)) {
            throw new IllegalArgumentException("Email does not exist. The domain is invalid or cannot receive emails.");
        }

        SendOtpResponse receipt = new SendOtpResponse(
                "If your account is eligible, you will receive a reset code valid for " + OTP_EXPIRY_MINUTES + " minutes.",
                maskEmail(cleanEmail));
        User user = userRepository.findByEmail(cleanEmail).orElse(null);
        if (user == null || !"active".equalsIgnoreCase(user.getAccountStatus())) return receipt;

        // Invalidate previous unused password reset tokens
        tokenRepository.invalidateAllForUserAndPurpose(user, PURPOSE_PASSWORD_RESET);

        String otpCode = String.format("%06d", secureRandom.nextInt(1_000_000));
        LocalDateTime now = LocalDateTime.now();
        TwoFactorToken token = new TwoFactorToken(
                user,
                otpCode,
                now,
                now.plusMinutes(OTP_EXPIRY_MINUTES),
                PURPOSE_PASSWORD_RESET
        );
        tokenRepository.save(token);

        logOtpDispatch("PASSWORD RESET OTP", cleanEmail);

        // Send real email to recipient's inbox
        emailService.sendOtpEmail(cleanEmail, user.getName(), otpCode, "Password Reset", OTP_EXPIRY_MINUTES);

        return receipt;
    }

    @Transactional(noRollbackFor = {OtpInvalidException.class, OtpExpiredException.class})
    public void resetPasswordWithOtp(ResetPasswordWithOtpRequest request) {
        String cleanEmail = request.getEmail().toLowerCase().trim();
        User user = userRepository.findByEmail(cleanEmail)
                .orElseThrow(() -> new ResourceNotFoundException("No account found with this email address"));

        verifyOtpAndResetPassword(user, request.getOtpCode(), request.getNewPassword(), request.getConfirmPassword(), PURPOSE_PASSWORD_RESET);
    }

    // =========================================================================
    // 1B. PASSWORD RESET VIA MOBILE SMS OTP
    // =========================================================================

    @Transactional
    public void sendSignupPhoneCode(Integer studentId) {
        User user = signupPhoneStudent(studentId);
        if (!user.isPhoneVerified()) issueSms(user, "VERIFY_PHONE");
    }

    @Transactional(noRollbackFor = {OtpInvalidException.class, OtpExpiredException.class, org.springframework.web.server.ResponseStatusException.class})
    public void verifySignupPhone(Integer studentId, String code) {
        User user = signupPhoneStudent(studentId);
        if (user.isPhoneVerified()) return;
        consumeSupabaseCode(user, "VERIFY_PHONE", code);
        user.setPhoneVerified(true);
        userRepository.save(user);
    }

    private User signupPhoneStudent(Integer id) {
        User user = userRepository.lockForPhoneVerification(id).orElseThrow();
        if (!"student".equals(user.getRole()) || !"active".equalsIgnoreCase(user.getAccountStatus())
                || user.getPhoneNumber() == null)
            throw new AccountStatusException("Mobile verification requires an active student account with a phone number.");
        return user;
    }

    private void issueSms(User user, String purpose) {
        tokenRepository.invalidateAllForUserAndPurpose(user, "VERIFY_PHONE");
        tokenRepository.invalidateAllForUserAndPurpose(user, "MOBILE_RESET");
        String phone = internationalPhone(user.getPhoneNumber());
        supabasePhoneAuth.send(phone, true);
        LocalDateTime now = LocalDateTime.now();
        tokenRepository.save(new TwoFactorToken(user, "000000", now, now.plusMinutes(OTP_EXPIRY_MINUTES), purpose));
    }

    @Transactional
    public SendOtpResponse sendMobilePasswordResetOtp(String phoneNumber) {
        String phone = SmsService.normalizePhoneNumber(phoneNumber);
        if (phone == null || !phone.matches("^\\+?[1-9]\\d{7,14}$"))
            throw new IllegalArgumentException("Please provide a valid mobile number with country code.");
        userRepository.findByPhoneNumber(phone).filter(User::isPhoneVerified)
                .filter(u -> "active".equalsIgnoreCase(u.getAccountStatus()))
                .ifPresent(u -> {
                    User locked = userRepository.lockForPhoneVerification(u.getId()).orElseThrow();
                    if (locked.isPhoneVerified() && phone.equals(locked.getPhoneNumber())) issueSms(locked, "MOBILE_RESET");
                });
        return new SendOtpResponse("If eligible, you will receive a reset code.", null, maskPhone(phone));
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.SERIALIZABLE,
            noRollbackFor = {OtpInvalidException.class, OtpExpiredException.class, org.springframework.web.server.ResponseStatusException.class})
    public void resetPasswordWithMobileOtp(ResetPasswordWithMobileOtpRequest request) {
        User match = userRepository.findByPhoneNumber(SmsService.normalizePhoneNumber(request.getPhoneNumber()))
                .filter(User::isPhoneVerified).orElseThrow(() -> new OtpInvalidException("Invalid or expired reset request."));
        User user = userRepository.lockForPhoneVerification(match.getId()).orElseThrow();
        if (!user.isPhoneVerified() || !java.util.Objects.equals(user.getPhoneNumber(), match.getPhoneNumber()))
            throw new OtpInvalidException("Invalid or expired reset request.");
        validateAccountStatus(user);
        if (!request.getNewPassword().equals(request.getConfirmPassword()))
            throw new IllegalArgumentException("New password and confirmation password do not match.");
        consumeSupabaseCode(user, "MOBILE_RESET", request.getOtpCode());
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        if (tokenBlacklistService != null) tokenBlacklistService.revokeAllUserTokens(user.getId());
    }

    private String internationalPhone(String phone) {
        if (phone == null || !phone.matches("^\\+[1-9]\\d{7,14}$"))
            throw new IllegalArgumentException("Use an international number starting with + and a country code.");
        return phone;
    }

    private void consumeSupabaseCode(User user, String purpose, String code) {
        TwoFactorToken challenge = tokenRepository.findLatestUnusedByUserAndPurpose(user, purpose)
                .orElseThrow(() -> new OtpInvalidException("Invalid or expired code."));
        if (challenge.isExpired() || challenge.getAttemptCount() >= MAX_ATTEMPTS)
            throw new OtpInvalidException("Invalid or expired code.");
        challenge.incrementAttempt();
        tokenRepository.save(challenge);
        supabasePhoneAuth.verify(internationalPhone(user.getPhoneNumber()), code);
        challenge.setUsed(true);
        tokenRepository.save(challenge);
    }

    private void verifyOtpAndResetPassword(User user, String otpCode, String newPassword, String confirmPassword, String purpose) {
        validateAccountStatus(user);

        if (!newPassword.equals(confirmPassword)) {
            throw new IllegalArgumentException("New password and confirmation password do not match.");
        }

        consumeCode(user, purpose, otpCode);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        if (tokenBlacklistService != null) {
            tokenBlacklistService.revokeAllUserTokens(user.getId());
        }

        log.info("[OTP Auth] Password reset completed for account {}", user.getId());
    }

    // =========================================================================
    private void consumeCode(User user, String purpose, String otpCode) {
        TwoFactorToken token = tokenRepository.findLatestUnusedByUserAndPurpose(user, purpose)
                .orElseThrow(() -> new OtpInvalidException("No active OTP found. Please request a new OTP first."));

        if (token.getAttemptCount() >= MAX_ATTEMPTS) {
            throw new TooManyOtpAttemptsException("Maximum OTP verification attempts exceeded. Please request a new OTP.");
        }

        if (token.isExpired()) {
            token.setUsed(true);
            tokenRepository.save(token);
            throw new OtpExpiredException("Your OTP has expired. Please request a new one.");
        }

        token.incrementAttempt();
        if (!token.getOtpCode().equals(otpCode.trim())) {
            tokenRepository.save(token);
            int remaining = MAX_ATTEMPTS - token.getAttemptCount();
            throw new OtpInvalidException("Invalid OTP code. " + remaining + " attempt(s) remaining.");
        }

        token.setUsed(true);
        tokenRepository.save(token);

    }

    // 2. LOGIN VIA EMAIL OTP (PASSWORDLESS AUTHENTICATION)
    // =========================================================================

    @Transactional
    public SendOtpResponse sendLoginOtp(String email) {
        String cleanEmail = email.toLowerCase().trim();
        User user = userRepository.findByEmail(cleanEmail)
                .orElseThrow(() -> new ResourceNotFoundException("No account found with this email address"));

        validateAccountStatus(user);

        tokenRepository.invalidateAllForUserAndPurpose(user, PURPOSE_LOGIN);

        String otpCode = String.format("%06d", secureRandom.nextInt(1_000_000));
        LocalDateTime now = LocalDateTime.now();
        TwoFactorToken token = new TwoFactorToken(
                user,
                otpCode,
                now,
                now.plusMinutes(OTP_EXPIRY_MINUTES),
                PURPOSE_LOGIN
        );
        tokenRepository.save(token);

        logOtpDispatch("LOGIN AUTHENTICATION OTP", cleanEmail);

        // Send real email to recipient's inbox
        emailService.sendOtpEmail(cleanEmail, user.getName(), otpCode, "Login Authentication", OTP_EXPIRY_MINUTES);

        return new SendOtpResponse(
                "Login OTP sent to your registered email address. It is valid for " + OTP_EXPIRY_MINUTES + " minutes.",
                maskEmail(cleanEmail)
        );
    }

    @Transactional(noRollbackFor = {OtpInvalidException.class, OtpExpiredException.class})
    public AuthResponse loginWithOtp(VerifyOtpLoginRequest request) {
        String cleanEmail = request.getEmail().toLowerCase().trim();
        User user = userRepository.findByEmail(cleanEmail)
                .orElseThrow(() -> new ResourceNotFoundException("No account found with this email address"));

        validateAccountStatus(user);

        TwoFactorToken token = tokenRepository.findLatestUnusedByUserAndPurpose(user, PURPOSE_LOGIN)
                .orElseThrow(() -> new OtpInvalidException("No active login OTP found. Please request an OTP first."));

        if (token.getAttemptCount() >= MAX_ATTEMPTS) {
            throw new TooManyOtpAttemptsException("Maximum OTP verification attempts exceeded. Please request a new OTP.");
        }

        if (token.isExpired()) {
            token.setUsed(true);
            tokenRepository.save(token);
            throw new OtpExpiredException("Your OTP has expired. Please request a new one.");
        }

        token.incrementAttempt();
        if (!token.getOtpCode().equals(request.getOtpCode().trim())) {
            tokenRepository.save(token);
            int remaining = MAX_ATTEMPTS - token.getAttemptCount();
            throw new OtpInvalidException("Invalid OTP code. " + remaining + " attempt(s) remaining.");
        }

        token.setUsed(true);
        tokenRepository.save(token);

        String tokenString = jwtUtil.generateToken(user.getId(), user.getRole());
        UserResponse userResponse = new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole()
        );

        return new AuthResponse("Login successful via OTP verification", tokenString, userResponse);
    }

    // =========================================================================
    // 3. CHANGE PASSWORD VIA CURRENT PASSWORD (AUTHENTICATED)
    // =========================================================================

    @Transactional
    public void changePasswordWithCurrentPassword(User currentUser, ChangePasswordRequest request) {
        if (currentUser == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }

        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Current password is incorrect.");
        }

        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new IllegalArgumentException("New password and confirmation password do not match.");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        if (tokenBlacklistService != null) {
            tokenBlacklistService.revokeAllUserTokens(user.getId());
        }

        log.info("[Password Change] User {} successfully changed password using current password", user.getEmail());
    }

    // =========================================================================
    // HELPER METHODS
    // =========================================================================

    private void requirePendingStudent(User user) {
        if (!"student".equals(user.getRole()) || !"pending".equalsIgnoreCase(user.getAccountStatus()))
            throw new AccountStatusException("Student registration is unavailable for this account");
    }

    private void validateAccountStatus(User user) {
        String status = user.getAccountStatus();
        if ("pending".equalsIgnoreCase(status)) {
            throw new AccountStatusException("Your instructor account is pending administrator approval");
        } else if ("suspended".equalsIgnoreCase(status)) {
            throw new AccountStatusException("Your account has been suspended. Please contact support");
        } else if ("rejected".equalsIgnoreCase(status)) {
            throw new AccountStatusException("Your instructor application was rejected");
        }
    }

    private void logOtpDispatch(String title, String email) {
        // OTP values are authentication secrets and must never be written to logs.
        // Mask the recipient as well so operational logs retain useful context
        // without exposing the full account identifier.
        log.info("[OTP Auth] {} dispatched to {} (expires in {} minutes)",
                title, maskEmail(email), OTP_EXPIRY_MINUTES);
    }

    private String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        String[] parts = email.split("@", 2);
        String local = parts[0];
        String domain = parts[1];
        if (local.length() <= 2) {
            return local.charAt(0) + "***@" + domain;
        }
        return local.substring(0, 2) + "***@" + domain;
    }

    private String maskPhone(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.length() < 4) return "***";
        int keepPrefix = phoneNumber.startsWith("+") ? 3 : 2;
        if (phoneNumber.length() <= keepPrefix + 2) {
            return "***" + phoneNumber.substring(phoneNumber.length() - 2);
        }
        return phoneNumber.substring(0, keepPrefix) + "****" + phoneNumber.substring(phoneNumber.length() - 2);
    }

    private boolean isDomainDeliverable(String email) {
        if (email == null || !email.contains("@")) {
            return false;
        }
        String domain = email.substring(email.indexOf('@') + 1).trim().toLowerCase();
        if (domain.isBlank() || !domain.contains(".")) {
            return false;
        }

        // Recognized domains and test environments
        if (domain.equals("gmail.com") ||
            domain.equals("yahoo.com") ||
            domain.equals("outlook.com") ||
            domain.equals("hotmail.com") ||
            domain.equals("icloud.com") ||
            domain.equals("dau.ac.in") ||
            domain.equals("example.com") ||
            domain.equals("random.com") ||
            domain.equals("focotech.com") ||
            domain.equals("test.com")) {
            return true;
        }

        try {
            java.util.Hashtable<String, String> env = new java.util.Hashtable<>();
            env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
            env.put("com.sun.jndi.dns.timeout.initial", "2000");
            env.put("com.sun.jndi.dns.timeout.retries", "1");
            javax.naming.directory.DirContext ictx = new javax.naming.directory.InitialDirContext(env);
            javax.naming.directory.Attributes attrs = ictx.getAttributes(domain, new String[]{"MX"});
            javax.naming.directory.Attribute attr = attrs.get("MX");
            if (attr != null && attr.size() > 0) {
                return true;
            }
            attrs = ictx.getAttributes(domain, new String[]{"A"});
            javax.naming.directory.Attribute aAttr = attrs.get("A");
            return aAttr != null && aAttr.size() > 0;
        } catch (Exception e) {
            log.warn("[OTP Auth] DNS MX lookup failed for domain {}: {}", domain, e.getMessage());
            return false;
        }
    }
}
