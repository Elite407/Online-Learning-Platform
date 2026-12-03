package com.olp.service;

import com.olp.dto.SelfServiceDataExportResponse;
import com.olp.entity.Enrollment;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.EnrollmentRepository;
import com.olp.repository.PaymentRepository;
import com.olp.repository.UserRepository;
import com.olp.security.UserSecurityIdentityCache;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * Implements GDPR / DPDP personal data export and right-to-erasure anonymization
 * while preserving immutable financial ledger and audit referential integrity (Issue #315, NFR-31).
 */
@Service
public class UserDataComplianceService {

    private final UserRepository userRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final PaymentRepository paymentRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenBlacklistService tokenBlacklistService;
    private final UserSecurityIdentityCache identityCache;
    private final AdminAuditService adminAuditService;

    @Autowired
    public UserDataComplianceService(
            UserRepository userRepository,
            EnrollmentRepository enrollmentRepository,
            PaymentRepository paymentRepository,
            PasswordEncoder passwordEncoder,
            @Autowired(required = false) TokenBlacklistService tokenBlacklistService,
            @Autowired(required = false) UserSecurityIdentityCache identityCache,
            @Autowired(required = false) AdminAuditService adminAuditService) {
        this.userRepository = userRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.paymentRepository = paymentRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenBlacklistService = tokenBlacklistService != null ? tokenBlacklistService : new TokenBlacklistService();
        this.identityCache = identityCache;
        this.adminAuditService = adminAuditService;
    }

    @Transactional(readOnly = true)
    public SelfServiceDataExportResponse exportUserData(User principal) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("id", user.getId());
        profile.put("name", user.getName());
        profile.put("email", user.getEmail());
        profile.put("phoneNumber", user.getPhoneNumber());
        profile.put("phoneVerified", user.isPhoneVerified());
        profile.put("role", user.getRole());
        profile.put("accountStatus", user.getAccountStatus());
        profile.put("createdAt", user.getCreatedAt());

        List<Map<String, Object>> enrollments = new ArrayList<>();
        for (Enrollment e : enrollmentRepository.findByStudentId(user.getId())) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("enrollmentId", e.getId());
            row.put("courseId", e.getCourse() != null ? e.getCourse().getId() : null);
            row.put("courseTitle", e.getCourse() != null ? e.getCourse().getTitle() : null);
            row.put("enrolledAt", e.getEnrolledAt());
            enrollments.add(row);
        }

        List<Map<String, Object>> payments = new ArrayList<>();
        for (Payment p : paymentRepository.findByStudentIdOrderByCreatedAtDesc(user.getId())) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("orderId", p.getOrderId());
            row.put("invoiceNumber", p.getInvoiceNumber());
            row.put("amount", p.getAmount());
            row.put("currency", p.getCurrency());
            row.put("status", p.getStatus());
            row.put("createdAt", p.getCreatedAt());
            payments.add(row);
        }

        SelfServiceDataExportResponse response = new SelfServiceDataExportResponse();
        response.setExportedAt(Instant.now());
        response.setProfile(profile);
        response.setEnrollments(enrollments);
        response.setPayments(payments);
        return response;
    }

    @Transactional
    public Map<String, Object> eraseUserAccount(User principal, String password, String bearerToken) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (password == null || password.isBlank() || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid password for account erasure confirmation");
        }

        // Anonymize PII while preserving immutable financial & audit foreign keys
        String anonymizedEmail = "deleted-" + user.getId() + "-" + UUID.randomUUID().toString().substring(0, 8) + "@anonymized.local";
        user.setName("Deleted User #" + user.getId());
        user.setEmail(anonymizedEmail);
        user.setPhoneNumber(null);
        user.setPhoneVerified(false);
        user.setAccountStatus("suspended");
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        userRepository.save(user);

        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            String rawJwt = bearerToken.substring(7).trim();
            if (!rawJwt.isEmpty()) {
                tokenBlacklistService.blacklistToken(rawJwt);
            }
        }
        if (identityCache != null) {
            identityCache.invalidate(user.getId());
        }
        if (adminAuditService != null) {
            adminAuditService.recordLog(user, "USER_RIGHT_TO_ERASURE", "USER", String.valueOf(user.getId()),
                    "Anonymized Account", "User exercised GDPR/DPDP right to erasure",
                    null, "ANONYMIZED", null);
        }

        return Map.of(
                "message", "Personal data anonymized and active sessions revoked.",
                "userId", user.getId(),
                "status", "ERASED"
        );
    }
}
