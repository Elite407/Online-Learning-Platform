package com.olp.controller;

import com.olp.dto.EarningsSummaryResponse;
import com.olp.entity.User;
import com.olp.service.InstructorEarningsSummaryService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Step 61 / FR-I48 — Instructor Earnings Summary Dashboard Controller.
 * Exposes reconciled earnings (sales - refunds - commission - taxes) from confirmed FR-PG04
 * payments, filterable by course and period.
 */
@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('instructor') or hasRole('admin')")
public class InstructorEarningsSummaryController {

    private final InstructorEarningsSummaryService earningsSummaryService;

    public InstructorEarningsSummaryController(InstructorEarningsSummaryService earningsSummaryService) {
        this.earningsSummaryService = earningsSummaryService;
    }

    /**
     * GET /api/instructor/earnings/summary
     * Returns overall totals, per-course breakdown, and period time-series (DAY/WEEK/MONTH)
     * across the instructor's own courses (or a single filtered courseId).
     */
    @GetMapping("/instructor/earnings/summary")
    public ResponseEntity<EarningsSummaryResponse> getEarningsSummary(
            @RequestParam(name = "courseId", required = false) Integer courseId,
            @RequestParam(name = "period", required = false, defaultValue = "ALL") String period,
            @RequestParam(name = "startDate", required = false) String startDate,
            @RequestParam(name = "endDate", required = false) String endDate,
            @RequestParam(name = "groupBy", required = false) String groupBy,
            Authentication authentication) {

        User currentUser = earningsSummaryService.resolveUser(authentication);
        EarningsSummaryResponse response = earningsSummaryService.getEarningsSummary(
                currentUser, courseId, period, startDate, endDate, groupBy);
        return ResponseEntity.ok(response);
    }

    /**
     * GET /api/instructor/courses/{courseId}/earnings/summary
     * Course-scoped earnings summary convenience endpoint (DR-05 restricted).
     */
    @GetMapping("/instructor/courses/{courseId}/earnings/summary")
    public ResponseEntity<EarningsSummaryResponse> getCourseEarningsSummary(
            @PathVariable Integer courseId,
            @RequestParam(name = "period", required = false, defaultValue = "ALL") String period,
            @RequestParam(name = "startDate", required = false) String startDate,
            @RequestParam(name = "endDate", required = false) String endDate,
            @RequestParam(name = "groupBy", required = false) String groupBy,
            Authentication authentication) {

        User currentUser = earningsSummaryService.resolveUser(authentication);
        EarningsSummaryResponse response = earningsSummaryService.getEarningsSummary(
                currentUser, courseId, period, startDate, endDate, groupBy);
        return ResponseEntity.ok(response);
    }

    /**
     * GET /api/instructor/earnings/transactions
     * Paginated confirmed-payment ledger rows backing the FR-I48 earnings summary dashboard.
     */
    @GetMapping("/instructor/earnings/transactions")
    public ResponseEntity<Map<String, Object>> getEarningsTransactions(
            @RequestParam(name = "courseId", required = false) Integer courseId,
            @RequestParam(name = "period", required = false, defaultValue = "ALL") String period,
            @RequestParam(name = "startDate", required = false) String startDate,
            @RequestParam(name = "endDate", required = false) String endDate,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "25") int size,
            Authentication authentication) {

        User currentUser = earningsSummaryService.resolveUser(authentication);
        return ResponseEntity.ok(earningsSummaryService.getEarningsTransactions(
                currentUser, courseId, period, startDate, endDate, page, size));
    }
}
