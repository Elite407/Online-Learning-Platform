package com.olp.service;

import com.olp.dto.BankPayoutRequest;
import com.olp.dto.PayoutAccountResponse;
import com.olp.dto.PayoutAccountUpsertRequest;
import com.olp.dto.PayoutAccountVerificationRequest;
import com.olp.entity.InstructorPayoutAccount;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.InstructorPayoutAccountRepository;
import com.olp.repository.UserRepository;
import com.olp.repository.WalletRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Step 63 / FR-I50 — Instructor Payout Account Details & Tax Identity Service (DR-PY07).
 * Validates BANK/UPI details + mandatory PAN, enforces own-name verification before first payout,
 * stores only gateway tokens and masked values, and forces re-verification on any change.
 */
@Service
public class InstructorPayoutAccountService {

    private static final Pattern BANK_ACCOUNT_PATTERN = Pattern.compile("^[0-9]{9,18}$");
    private static final Pattern IFSC_PATTERN = Pattern.compile("^[A-Z]{4}0[A-Z0-9]{6}$");
    private static final Pattern UPI_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]{2,64}@[a-zA-Z0-9]{2,64}$");
    private static final Pattern PAN_PATTERN = Pattern.compile("^[A-Z]{5}[0-9]{4}[A-Z]$");
    private static final Pattern GSTIN_PATTERN = Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");
    private static final Pattern COUNTRY_PATTERN = Pattern.compile("^[A-Z]{2,3}$");

    private final InstructorPayoutAccountRepository accountRepository;
    private final UserRepository userRepository;
    private final WalletRepository lockRepository;
    private final PaymentGateway paymentGateway;
    private final PaymentAuditService paymentAuditService;

    public InstructorPayoutAccountService(
            InstructorPayoutAccountRepository accountRepository,
            UserRepository userRepository,
            WalletRepository lockRepository,
            PaymentGateway paymentGateway,
            PaymentAuditService paymentAuditService) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.lockRepository = lockRepository;
        this.paymentGateway = paymentGateway;
        this.paymentAuditService = paymentAuditService;
    }

    /**
     * Resolves the authenticated User from Spring Security Authentication.
     */
    @Transactional(readOnly = true)
    public User resolveUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authentication required.");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof User user) {
            return user;
        }
        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new AccessDeniedException("Authenticated user not found."));
    }

    /**
     * Returns the instructor's current payout account details (masked only; never raw sensitive values).
     */
    @Transactional(readOnly = true)
    public PayoutAccountResponse getCurrentAccount(User currentUser, Integer requestedInstructorId) {
        requireInstructorOrAdmin(currentUser);
        Integer targetInstructorId = resolveTargetInstructorId(currentUser, requestedInstructorId);

        Optional<InstructorPayoutAccount> existing = accountRepository.findByInstructorId(targetInstructorId);
        if (existing.isEmpty()) {
            PayoutAccountResponse empty = new PayoutAccountResponse();
            empty.setConfigured(false);
            empty.setInstructorId(targetInstructorId);
            empty.setInstructorName(resolveUserName(currentUser, targetInstructorId));
            empty.setVerificationStatus("NOT_CONFIGURED");
            empty.setEligibleForPayout(false);
            empty.setReverificationRequired(false);
            empty.setPanProvided(false);
            empty.setGatewayTokenized(false);
            empty.setMessage("No payout account configured yet. Submit your bank or UPI details with PAN for verification (DR-PY07).");
            return empty;
        }
        return toResponse(existing.get(), null);
    }

    /**
     * Lightweight eligibility & verification status check for dashboards and pre-payout UI checks.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getAccountStatus(User currentUser) {
        requireInstructorOrAdmin(currentUser);
        PayoutAccountResponse response = getCurrentAccount(currentUser, currentUser.getId());
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("configured", response.isConfigured());
        status.put("accountType", response.getAccountType());
        status.put("maskedAccount", response.getMaskedAccount());
        status.put("maskedPan", response.getMaskedPan());
        status.put("verificationStatus", response.getVerificationStatus());
        status.put("verificationVersion", response.getVerificationVersion());
        status.put("nameMatchVerified", response.isNameMatchVerified());
        status.put("panProvided", response.isPanProvided());
        status.put("eligibleForPayout", response.isEligibleForPayout());
        status.put("reverificationRequired", response.isReverificationRequired());
        status.put("rejectionReason", response.getRejectionReason());
        return status;
    }

    /**
     * Saves or updates an instructor's BANK or UPI payout account and required PAN/tax details.
     * Enforces DR-PY07 own-name verification, stores only gateway tokens & masked details,
     * and triggers re-verification whenever any detail changes.
     */
    @Transactional
    public PayoutAccountResponse upsertPayoutAccount(User instructor, PayoutAccountUpsertRequest request) {
        requireInstructorOnly(instructor);
        if (request == null) {
            throw new IllegalArgumentException("Payout account details are required.");
        }
        if (!request.isConsent()) {
            throw new IllegalArgumentException("Explicit consent is required to store and verify payout details.");
        }

        String accountType = normalizeUpper(request.getAccountType());
        if (!"BANK".equals(accountType) && !"UPI".equals(accountType)) {
            throw new IllegalArgumentException("accountType must be either BANK or UPI.");
        }

        // DR-PY07: Account must be in the instructor's own registered legal name
        String holderName = cleanText(request.getAccountHolderName());
        if (holderName == null || holderName.length() < 2 || holderName.length() > 150) {
            throw new IllegalArgumentException("Account holder name is required.");
        }
        if (!namesMatchInstructor(holderName, instructor.getName())) {
            throw new IllegalArgumentException(
                    "Account holder name must match the instructor's registered legal name (DR-PY07).");
        }

        // Mandatory tax/identity detail: PAN
        String normalizedPan = normalizeUpper(request.getPanNumber());
        if (normalizedPan == null || !PAN_PATTERN.matcher(normalizedPan).matches()) {
            throw new IllegalArgumentException(
                    "Valid 10-character PAN (e.g., ABCDE1234F) is required for tax compliance and TDS reporting.");
        }
        String maskedPan = maskPan(normalizedPan);
        String panHash = sha256Hex("PAN:" + normalizedPan);

        // Optional GSTIN validation
        String normalizedGstin = normalizeUpper(request.getGstin());
        if (normalizedGstin != null && !GSTIN_PATTERN.matcher(normalizedGstin).matches()) {
            throw new IllegalArgumentException("Invalid 15-character GSTIN format.");
        }

        String residency = normalizeUpper(request.getTaxResidencyCountry());
        if (residency == null) {
            residency = "IN";
        } else if (!COUNTRY_PATTERN.matcher(residency).matches()) {
            throw new IllegalArgumentException("taxResidencyCountry must be a valid ISO country code (e.g., IN).");
        }

        String maskedAccount;
        String gatewayToken;
        String bankName = null;
        String ifscCode = null;
        String upiProvider = null;
        String rawCredentialForFingerprint;

        if ("BANK".equals(accountType)) {
            String rawAccountNumber = cleanDigits(request.getAccountNumber());
            if (rawAccountNumber == null || !BANK_ACCOUNT_PATTERN.matcher(rawAccountNumber).matches()) {
                throw new IllegalArgumentException("Bank account number must be 9 to 18 numeric digits.");
            }
            ifscCode = normalizeUpper(request.getIfscCode());
            if (ifscCode == null || !IFSC_PATTERN.matcher(ifscCode).matches()) {
                throw new IllegalArgumentException("IFSC code must be 11 characters in standard format (e.g., HDFC0001234).");
            }
            bankName = cleanText(request.getBankName());
            if (bankName == null || bankName.length() < 2 || bankName.length() > 120) {
                throw new IllegalArgumentException("Bank name must be between 2 and 120 characters.");
            }
            BankPayoutRequest bankRequest = new BankPayoutRequest(rawAccountNumber, ifscCode, bankName);
            gatewayToken = paymentGateway.linkBankAccount(bankRequest, holderName);
            maskedAccount = maskBankAccount(rawAccountNumber);
            rawCredentialForFingerprint = rawAccountNumber + "|" + ifscCode + "|" + bankName.toUpperCase(Locale.ROOT);
        } else {
            String rawUpi = cleanText(request.getUpiId());
            if (rawUpi == null || !UPI_PATTERN.matcher(rawUpi).matches()) {
                throw new IllegalArgumentException("Valid UPI ID (VPA) is required (e.g., instructor@okhdfcbank).");
            }
            String normalizedUpi = rawUpi.toLowerCase(Locale.ROOT);
            int atIdx = normalizedUpi.indexOf('@');
            upiProvider = normalizedUpi.substring(atIdx);
            maskedAccount = maskUpiId(normalizedUpi);
            String methodTok = paymentGateway.createMethodToken("upi");
            gatewayToken = "sim_upi_" + methodTok.replace("simtok_", "");
            rawCredentialForFingerprint = normalizedUpi;
        }

        String fingerprint = sha256Hex(String.join("|",
                accountType,
                normalizeName(holderName),
                rawCredentialForFingerprint,
                normalizedPan,
                normalizedGstin == null ? "" : normalizedGstin,
                residency
        ));

        // Serialize concurrent updates for the same instructor
        lockRepository.lockStudent(instructor.getId());

        Optional<InstructorPayoutAccount> existingOpt = accountRepository.findByInstructorId(instructor.getId());
        boolean isUpdate = existingOpt.isPresent();
        InstructorPayoutAccount account = existingOpt.orElseGet(InstructorPayoutAccount::new);

        boolean detailsChanged = !isUpdate || !fingerprint.equals(account.getDetailsFingerprint());
        boolean wasVerified = isUpdate && "VERIFIED".equalsIgnoreCase(account.getVerificationStatus());

        if (isUpdate && !detailsChanged) {
            return toResponse(account, "No changes detected; existing payout account details and verification status retained.");
        }

        account.setInstructor(instructor);
        account.setAccountType(accountType);
        account.setAccountHolderName(holderName);
        account.setNameMatchVerified(Boolean.TRUE);
        account.setGatewayAccountToken(gatewayToken);
        account.setMaskedAccount(maskedAccount);
        account.setBankName(bankName);
        account.setIfscCode(ifscCode);
        account.setUpiProvider(upiProvider);
        account.setMaskedPan(maskedPan);
        account.setPanHash(panHash);
        account.setGstin(normalizedGstin);
        account.setTaxResidencyCountry(residency);
        account.setDetailsFingerprint(fingerprint);
        account.setConsentGiven(Boolean.TRUE);
        account.setConsentGivenAt(LocalDateTime.now());
        account.setRejectionReason(null);
        account.setLastChangeReason(cleanText(request.getChangeReason()));

        // Re-verify whenever details change (DR-PY07 / FR-I50)
        if (wasVerified) {
            account.setVerificationStatus("REVERIFICATION_REQUIRED");
            account.setVerificationVersion((account.getVerificationVersion() == null ? 1 : account.getVerificationVersion()) + 1);
            account.setVerifiedBy(null);
            account.setVerifiedAt(null);
        } else {
            account.setVerificationStatus("PENDING");
            account.setVerificationVersion(isUpdate
                    ? (account.getVerificationVersion() == null ? 1 : account.getVerificationVersion()) + 1
                    : 1);
            account.setVerifiedBy(null);
            account.setVerifiedAt(null);
        }

        InstructorPayoutAccount saved = accountRepository.save(account);

        String auditType = wasVerified ? "payout.account.reverification_required" : "payout.account.submitted";
        Map<String, Object> auditData = new LinkedHashMap<>();
        auditData.put("accountId", saved.getId());
        auditData.put("instructorId", instructor.getId());
        auditData.put("accountType", saved.getAccountType());
        auditData.put("maskedAccount", saved.getMaskedAccount());
        auditData.put("maskedPan", saved.getMaskedPan());
        auditData.put("verificationStatus", saved.getVerificationStatus());
        auditData.put("verificationVersion", saved.getVerificationVersion());
        auditData.put("nameMatchVerified", true);
        paymentAuditService.record("payout-acct-" + UUID.randomUUID(), auditType, auditData);

        String message = wasVerified
                ? "Payout account details updated. Re-verification is required before your next payout (DR-PY07)."
                : "Payout account and PAN details submitted for verification prior to payout (DR-PY07).";
        return toResponse(saved, message);
    }

    /**
     * Admin endpoint: Lists all instructor payout accounts awaiting initial verification or re-verification.
     */
    @Transactional(readOnly = true)
    public List<PayoutAccountResponse> listPendingVerifications(User admin) {
        requireAdminOnly(admin);
        return accountRepository.findByVerificationStatusInOrderByUpdatedAtAsc(
                        List.of("PENDING", "REVERIFICATION_REQUIRED"))
                .stream()
                .map(acc -> toResponse(acc, null))
                .toList();
    }

    /**
     * Admin endpoint: Approves or rejects an instructor's payout account after verifying own-name & PAN/tax identity.
     */
    @Transactional
    public PayoutAccountResponse verifyAccount(
            User admin,
            Integer instructorId,
            PayoutAccountVerificationRequest request) {

        requireAdminOnly(admin);
        if (instructorId == null || instructorId < 1) {
            throw new IllegalArgumentException("Valid instructorId is required.");
        }
        if (request == null) {
            throw new IllegalArgumentException("Verification decision payload is required.");
        }
        String reason = cleanText(request.getReason());
        if (reason == null || reason.length() < 5) {
            throw new IllegalArgumentException("Verification reason (at least 5 characters) is required.");
        }

        lockRepository.lockStudent(instructorId);
        InstructorPayoutAccount account = accountRepository.findByInstructorId(instructorId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Payout account not found for instructor: " + instructorId));

        if (request.getExpectedVersion() != null
                && !request.getExpectedVersion().equals(account.getVerificationVersion())) {
            throw new IllegalStateException(
                    "Payout account details changed while under review (expected v" + request.getExpectedVersion()
                            + ", current v" + account.getVerificationVersion() + "). Reload and re-verify.");
        }

        if (request.isApproved()) {
            if (!request.isIdentityChecked() || !request.isNameVerified()) {
                throw new IllegalArgumentException(
                        "Both identityChecked (PAN/tax verification) and nameVerified (DR-PY07 own-name check) must be confirmed before approval.");
            }
            if (!namesMatchInstructor(account.getAccountHolderName(), account.getInstructor().getName())) {
                throw new IllegalStateException(
                        "Cannot approve: Account holder name no longer matches instructor's profile name (DR-PY07).");
            }
            account.setVerificationStatus("VERIFIED");
            account.setNameMatchVerified(Boolean.TRUE);
            account.setVerifiedBy(admin);
            account.setVerifiedAt(LocalDateTime.now());
            account.setRejectionReason(null);
        } else {
            account.setVerificationStatus("REJECTED");
            account.setVerifiedBy(admin);
            account.setVerifiedAt(null);
            account.setRejectionReason(reason);
        }

        InstructorPayoutAccount saved = accountRepository.save(account);

        Map<String, Object> auditData = new LinkedHashMap<>();
        auditData.put("accountId", saved.getId());
        auditData.put("instructorId", instructorId);
        auditData.put("actorId", admin.getId());
        auditData.put("verificationVersion", saved.getVerificationVersion());
        auditData.put("verificationStatus", saved.getVerificationStatus());
        auditData.put("identityChecked", request.isIdentityChecked());
        auditData.put("nameVerified", request.isNameVerified());
        auditData.put("reason", reason);
        paymentAuditService.record("payout-acct-decision-" + UUID.randomUUID(), "payout.account.verified", auditData);

        String message = request.isApproved()
                ? "Instructor payout account verified and enabled for payouts."
                : "Instructor payout account rejected; instructor must submit corrected details.";
        return toResponse(saved, message);
    }

    /**
     * Internal pre-payout verification gate (DR-PY07) used by InstructorPayoutService.
     * - Returns empty Optional if instructor has not configured an FR-I50 account (allows legacy fallback).
     * - Throws IllegalStateException if instructor configured an FR-I50 account that is NOT verified
     *   (e.g., PENDING, REVERIFICATION_REQUIRED, REJECTED, or name mismatch).
     * - Returns the verified InstructorPayoutAccount (with gatewayAccountToken) when eligible!
     */
    @Transactional(readOnly = true)
    public Optional<InstructorPayoutAccount> findAndEnforceVerifiedAccountForPayout(User instructor) {
        if (instructor == null || instructor.getId() == null) {
            return Optional.empty();
        }
        Optional<InstructorPayoutAccount> opt = accountRepository.findByInstructorId(instructor.getId());
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        InstructorPayoutAccount account = opt.get();
        if (!account.isVerifiedForPayout()) {
            throw new IllegalStateException(
                    "Payout blocked (DR-PY07): Your payout account is currently '" + account.getVerificationStatus()
                            + "'. Complete own-name and PAN verification before requesting a payout.");
        }
        if (!namesMatchInstructor(account.getAccountHolderName(), instructor.getName())) {
            throw new IllegalStateException(
                    "Payout blocked (DR-PY07): Account holder name does not match instructor profile name. Please re-verify your payout account.");
        }
        return Optional.of(account);
    }

    /**
     * Read-only lookup for TDS statements (FR-I72) to snapshot masked PAN and masked payout destination.
     */
    @Transactional(readOnly = true)
    public Optional<InstructorPayoutAccount> findByInstructorId(Integer instructorId) {
        if (instructorId == null) {
            return Optional.empty();
        }
        return accountRepository.findByInstructorId(instructorId);
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private PayoutAccountResponse toResponse(InstructorPayoutAccount account, String message) {
        PayoutAccountResponse dto = new PayoutAccountResponse();
        dto.setConfigured(true);
        dto.setAccountId(account.getId());
        if (account.getInstructor() != null) {
            dto.setInstructorId(account.getInstructor().getId());
            dto.setInstructorName(account.getInstructor().getName());
        }
        dto.setAccountType(account.getAccountType());
        dto.setAccountHolderName(account.getAccountHolderName());
        dto.setNameMatchVerified(Boolean.TRUE.equals(account.getNameMatchVerified()));
        dto.setMaskedAccount(account.getMaskedAccount());
        dto.setGatewayTokenized(account.getGatewayAccountToken() != null && !account.getGatewayAccountToken().isBlank());
        dto.setBankName(account.getBankName());
        dto.setIfscCode(account.getIfscCode());
        dto.setUpiProvider(account.getUpiProvider());
        dto.setMaskedPan(account.getMaskedPan());
        dto.setPanProvided(account.getMaskedPan() != null && !account.getMaskedPan().isBlank());
        dto.setGstin(account.getGstin());
        dto.setTaxResidencyCountry(account.getTaxResidencyCountry());
        dto.setVerificationStatus(account.getVerificationStatus());
        dto.setVerificationVersion(account.getVerificationVersion());
        dto.setEligibleForPayout(account.isVerifiedForPayout());
        dto.setReverificationRequired("REVERIFICATION_REQUIRED".equalsIgnoreCase(account.getVerificationStatus()));
        dto.setConsentGiven(Boolean.TRUE.equals(account.getConsentGiven()));
        dto.setConsentGivenAt(account.getConsentGivenAt());
        dto.setVerifiedAt(account.getVerifiedAt());
        if (account.getVerifiedBy() != null) {
            dto.setVerifiedByName(account.getVerifiedBy().getName());
        }
        dto.setRejectionReason(account.getRejectionReason());
        dto.setLastChangeReason(account.getLastChangeReason());
        dto.setCreatedAt(account.getCreatedAt());
        dto.setUpdatedAt(account.getUpdatedAt());
        dto.setMessage(message);
        return dto;
    }

    private void requireInstructorOrAdmin(User user) {
        if (user == null || (!"instructor".equalsIgnoreCase(user.getRole()) && !"admin".equalsIgnoreCase(user.getRole()))) {
            throw new AccessDeniedException("Instructor or Administrator role required.");
        }
    }

    private void requireInstructorOnly(User user) {
        if (user == null || !"instructor".equalsIgnoreCase(user.getRole())) {
            throw new AccessDeniedException("Instructor account required.");
        }
    }

    private void requireAdminOnly(User user) {
        if (user == null || !"admin".equalsIgnoreCase(user.getRole())) {
            throw new AccessDeniedException("Administrator privileges required.");
        }
    }

    private Integer resolveTargetInstructorId(User currentUser, Integer requestedInstructorId) {
        boolean isAdmin = "admin".equalsIgnoreCase(currentUser.getRole());
        if (isAdmin && requestedInstructorId != null) {
            return requestedInstructorId;
        }
        if (!isAdmin && requestedInstructorId != null && !requestedInstructorId.equals(currentUser.getId())) {
            throw new AccessDeniedException("Instructors may only access their own payout account details.");
        }
        return currentUser.getId();
    }

    private String resolveUserName(User currentUser, Integer targetInstructorId) {
        if (currentUser.getId().equals(targetInstructorId)) {
            return currentUser.getName();
        }
        return userRepository.findById(targetInstructorId)
                .map(User::getName)
                .orElse("Instructor #" + targetInstructorId);
    }

    private static boolean namesMatchInstructor(String holderName, String instructorName) {
        if (holderName == null || instructorName == null) {
            return false;
        }
        return normalizeName(holderName).equalsIgnoreCase(normalizeName(instructorName));
    }

    private static String normalizeName(String raw) {
        return raw.trim().replaceAll("\\s+", " ");
    }

    private static String maskBankAccount(String accountNumber) {
        return "•••• " + accountNumber.substring(accountNumber.length() - 4);
    }

    private static String maskUpiId(String upiId) {
        int at = upiId.indexOf('@');
        String local = upiId.substring(0, at);
        String domain = upiId.substring(at);
        String visiblePrefix = local.length() <= 2 ? local.substring(0, 1) : local.substring(0, 2);
        return visiblePrefix + "•••" + domain;
    }

    private static String maskPan(String pan) {
        return pan.substring(0, 2) + "•••••" + pan.substring(7);
    }

    private static String cleanText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String normalizeUpper(String value) {
        String cleaned = cleanText(value);
        return cleaned == null ? null : cleaned.toUpperCase(Locale.ROOT);
    }

    private static String cleanDigits(String value) {
        if (value == null) {
            return null;
        }
        String digits = value.replaceAll("[\\s-]", "");
        return digits.isEmpty() ? null : digits;
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable.", ex);
        }
    }
}
