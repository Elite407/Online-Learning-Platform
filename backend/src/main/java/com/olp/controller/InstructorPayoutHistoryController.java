package com.olp.controller;

import com.olp.dto.PayoutDetailResponse;
import com.olp.dto.PayoutHistoryResponse;
import com.olp.dto.PayoutStatusSummaryDto;
import com.olp.entity.User;
import com.olp.service.InstructorPayoutHistoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Step 62 / FR-I49 — Instructor Payout History and Status Controller.
 * Lists payouts with date, amount, canonical status (pending, successful, failed, delayed, held),
 * gateway reference, webhook transition timeline, and active dispute holds (DR-PY09).
 */
@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('instructor') or hasRole('admin')")
public class InstructorPayoutHistoryController {

    private final InstructorPayoutHistoryService payoutHistoryService;

    public InstructorPayoutHistoryController(InstructorPayoutHistoryService payoutHistoryService) {
        this.payoutHistoryService = payoutHistoryService;
    }

    /**
     * GET /api/instructor/payouts
     * Lists instructor payouts with date, amount, canonical status, and gateway reference.
     * Supports filtering by status (ALL, pending, successful, failed, delayed, held),
     * date range (startDate, endDate), search query, and pagination.
     */
    @GetMapping("/instructor/payouts")
    public ResponseEntity<PayoutHistoryResponse> getPayoutHistory(
            @RequestParam(name = "instructorId", required = false) Integer instructorId,
            @RequestParam(name = "status", required = false, defaultValue = "ALL") String status,
            @RequestParam(name = "startDate", required = false) String startDate,
            @RequestParam(name = "endDate", required = false) String endDate,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            Authentication authentication) {

        User currentUser = payoutHistoryService.resolveUser(authentication);
        PayoutHistoryResponse response = payoutHistoryService.getPayoutHistory(
                currentUser, instructorId, status, startDate, endDate, search, page, size);
        return ResponseEntity.ok(response);
    }

    /**
     * GET /api/instructor/payouts/summary
     * Returns payout counts and totals broken down by status (pending, successful, failed, delayed, held).
     */
    @GetMapping("/instructor/payouts/summary")
    public ResponseEntity<PayoutStatusSummaryDto> getPayoutSummary(
            @RequestParam(name = "instructorId", required = false) Integer instructorId,
            Authentication authentication) {

        User currentUser = payoutHistoryService.resolveUser(authentication);
        PayoutStatusSummaryDto summary = payoutHistoryService.getPayoutStatusSummary(currentUser, instructorId);
        return ResponseEntity.ok(summary);
    }

    /**
     * GET /api/instructor/payouts/{gatewayReference}
     * Returns detailed payout information along with its webhook and dispute status timeline.
     */
    @GetMapping("/instructor/payouts/{gatewayReference}")
    public ResponseEntity<PayoutDetailResponse> getPayoutDetail(
            @PathVariable String gatewayReference,
            Authentication authentication) {

        User currentUser = payoutHistoryService.resolveUser(authentication);
        PayoutDetailResponse detail = payoutHistoryService.getPayoutDetail(currentUser, gatewayReference);
        return ResponseEntity.ok(detail);
    }
}
