package com.olp.controller;

import com.olp.dto.AdminTransactionRecordResponse;
import com.olp.dto.PaymentSimulationDtos.*;
import com.olp.entity.User;
import com.olp.service.AdminFinanceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Unified Admin Financial Oversight Controller (Phase 7: ADM-044..047).
 */
@RestController
@RequestMapping("/api/admin/finance")
@PreAuthorize("@rbac.hasPermission('MANAGE_FINANCE')")
public class AdminFinanceController {

    private final AdminFinanceService adminFinanceService;

    @Autowired
    public AdminFinanceController(AdminFinanceService adminFinanceService) {
        this.adminFinanceService = adminFinanceService;
    }

    /** ADM-044 (FR-A23): Unified view of all payments, refunds, and instructor payouts. */
    @GetMapping("/transactions")
    public ResponseEntity<List<AdminTransactionRecordResponse>> getAllTransactions(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(adminFinanceService.getAllTransactions(type, status, search));
    }

    /** ADM-045 (FR-A24): Exceptional refund queue. */
    @GetMapping("/refunds/exceptions/queue")
    public ResponseEntity<RefundQueueResponse> getExceptionalRefundQueue(
            @AuthenticationPrincipal User admin,
            @RequestParam(defaultValue = "pending") String status,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(adminFinanceService.getExceptionalRefundQueue(admin, status, search, page, size));
    }

    /** ADM-045 (FR-A24): Approve or reject an exceptional refund request. */
    @PostMapping("/refunds/exceptions/{id}/decision")
    public ResponseEntity<Map<String, Object>> decideExceptionalRefund(
            @AuthenticationPrincipal User admin,
            @PathVariable String id,
            @RequestBody Map<String, String> body) {
        if (body == null) {
            throw new IllegalArgumentException("Decision request body is required.");
        }
        BigDecimal approvedAmount = null;
        String rawAmount = body.get("approvedAmount");
        if (rawAmount != null && !rawAmount.isBlank()) {
            approvedAmount = new BigDecimal(rawAmount.trim());
        }
        return ResponseEntity.ok(adminFinanceService.decideExceptionalRefund(
                admin, id, body.get("decision"), body.get("reason"), approvedAmount));
    }

    /** ADM-046 (FR-A25): View platform pricing & commission policy. */
    @GetMapping("/policy")
    public ResponseEntity<Map<String, Object>> getPricingPolicy() {
        return ResponseEntity.ok(adminFinanceService.getPricingPolicy());
    }

    /** ADM-046 (FR-A25): Update platform pricing, commission, and tax policy. */
    @PutMapping("/policy")
    public ResponseEntity<Map<String, Object>> updatePricingPolicy(
            @AuthenticationPrincipal User admin,
            @RequestBody PaymentPolicyUpdateRequest request) {
        return ResponseEntity.ok(adminFinanceService.updatePricingPolicy(admin, request));
    }

    /** ADM-047 (FR-A26): Settle/initiate an instructor payout. */
    @PostMapping("/payouts/{earningId}/settle")
    public ResponseEntity<Map<String, String>> settlePayout(
            @AuthenticationPrincipal User admin,
            @PathVariable Integer earningId) {
        return ResponseEntity.ok(adminFinanceService.settlePayout(admin, earningId));
    }

    /** ADM-047 (FR-A26): Halt an instructor payout due to dispute or policy violation. */
    @PostMapping("/payouts/{earningId}/halt")
    public ResponseEntity<Map<String, String>> haltPayout(
            @AuthenticationPrincipal User admin,
            @PathVariable Integer earningId,
            @RequestBody(required = false) Map<String, String> body) {
        String reason = body != null ? body.get("reason") : null;
        return ResponseEntity.ok(adminFinanceService.haltPayout(admin, earningId, reason));
    }

    /** ADM-047 (FR-A26): Release hold on an instructor payout. */
    @PostMapping("/payouts/{earningId}/unhalt")
    public ResponseEntity<Map<String, String>> unhaltPayout(
            @AuthenticationPrincipal User admin,
            @PathVariable Integer earningId,
            @RequestBody(required = false) Map<String, String> body) {
        String reason = body != null ? body.get("reason") : null;
        return ResponseEntity.ok(adminFinanceService.unhaltPayout(admin, earningId, reason));
    }
}
