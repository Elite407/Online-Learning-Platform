package com.olp.controller;

import com.olp.dto.PayoutAccountResponse;
import com.olp.dto.PayoutAccountUpsertRequest;
import com.olp.dto.PayoutAccountVerificationRequest;
import com.olp.entity.User;
import com.olp.service.InstructorPayoutAccountService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Step 63 / FR-I50 — Instructor Payout Account Details & Verification Controller (DR-PY07).
 * Manages BANK/UPI payout details + mandatory PAN/tax identity, masked storage,
 * re-verification on edits, and admin verification workflow.
 */
@RestController
@RequestMapping("/api")
public class InstructorPayoutAccountController {

    private final InstructorPayoutAccountService payoutAccountService;

    public InstructorPayoutAccountController(InstructorPayoutAccountService payoutAccountService) {
        this.payoutAccountService = payoutAccountService;
    }

    /**
     * GET /api/instructor/payout-account
     * Returns masked payout account & PAN details and verification status.
     */
    @GetMapping("/instructor/payout-account")
    @PreAuthorize("hasRole('instructor') or hasRole('admin')")
    public ResponseEntity<PayoutAccountResponse> getPayoutAccount(
            @RequestParam(name = "instructorId", required = false) Integer instructorId,
            Authentication authentication) {

        User currentUser = payoutAccountService.resolveUser(authentication);
        return ResponseEntity.ok(payoutAccountService.getCurrentAccount(currentUser, instructorId));
    }

    /**
     * PUT /api/instructor/payout-account
     * Creates or updates instructor BANK or UPI payout details with mandatory PAN (DR-PY07).
     * Re-triggers verification whenever details change.
     */
    @PutMapping("/instructor/payout-account")
    @PreAuthorize("hasRole('instructor')")
    public ResponseEntity<PayoutAccountResponse> upsertPayoutAccount(
            @RequestBody PayoutAccountUpsertRequest request,
            Authentication authentication) {

        User instructor = payoutAccountService.resolveUser(authentication);
        return ResponseEntity.ok(payoutAccountService.upsertPayoutAccount(instructor, request));
    }

    /**
     * GET /api/instructor/payout-account/status
     * Lightweight pre-payout verification & eligibility check.
     */
    @GetMapping("/instructor/payout-account/status")
    @PreAuthorize("hasRole('instructor') or hasRole('admin')")
    public ResponseEntity<Map<String, Object>> getPayoutAccountStatus(Authentication authentication) {
        User currentUser = payoutAccountService.resolveUser(authentication);
        return ResponseEntity.ok(payoutAccountService.getAccountStatus(currentUser));
    }

    /**
     * GET /api/admin/payout-accounts/pending
     * Lists instructor payout accounts awaiting initial verification or re-verification.
     */
    @GetMapping("/admin/payout-accounts/pending")
    @PreAuthorize("hasRole('admin')")
    public ResponseEntity<List<PayoutAccountResponse>> listPendingVerifications(Authentication authentication) {
        User admin = payoutAccountService.resolveUser(authentication);
        return ResponseEntity.ok(payoutAccountService.listPendingVerifications(admin));
    }

    /**
     * POST /api/admin/payout-accounts/{instructorId}/verify
     * Admin approves or rejects an instructor payout account after own-name & PAN/identity checks.
     */
    @PostMapping("/admin/payout-accounts/{instructorId}/verify")
    @PreAuthorize("hasRole('admin')")
    public ResponseEntity<PayoutAccountResponse> verifyPayoutAccount(
            @PathVariable Integer instructorId,
            @RequestBody PayoutAccountVerificationRequest request,
            Authentication authentication) {

        User admin = payoutAccountService.resolveUser(authentication);
        return ResponseEntity.ok(payoutAccountService.verifyAccount(admin, instructorId, request));
    }
}
