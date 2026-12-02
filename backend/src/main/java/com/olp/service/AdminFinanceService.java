package com.olp.service;

import com.olp.dto.AdminTransactionRecordResponse;
import com.olp.dto.PaymentSimulationDtos.*;
import com.olp.entity.InstructorEarning;
import com.olp.entity.Payment;
import com.olp.entity.Refund;
import com.olp.entity.User;
import com.olp.repository.InstructorEarningRepository;
import com.olp.repository.PaymentRepository;
import com.olp.repository.RefundRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

/**
 * Service for Phase 7 Admin Financial Oversight:
 * - ADM-044 (FR-A23): Unified transaction records (payments, refunds, instructor payouts)
 * - ADM-045 (FR-A24): Exceptional refund queue & decisions with audit logging
 * - ADM-046 (FR-A25): Pricing rules & commission policy management with audit logging
 * - ADM-047 (FR-A26): Initiate or halt instructor payouts with audit logging
 */
@Service
public class AdminFinanceService {

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final InstructorEarningRepository earningRepository;
    private final ExceptionalRefundService exceptionalRefundService;
    private final PaymentPolicyService paymentPolicyService;
    private final InstructorPayoutService instructorPayoutService;
    private final AdminAuditService adminAuditService;

    @Autowired
    public AdminFinanceService(
            PaymentRepository paymentRepository,
            RefundRepository refundRepository,
            InstructorEarningRepository earningRepository,
            @Autowired(required = false) ExceptionalRefundService exceptionalRefundService,
            @Autowired(required = false) PaymentPolicyService paymentPolicyService,
            @Autowired(required = false) InstructorPayoutService instructorPayoutService,
            @Autowired(required = false) AdminAuditService adminAuditService) {
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.earningRepository = earningRepository;
        this.exceptionalRefundService = exceptionalRefundService;
        this.paymentPolicyService = paymentPolicyService;
        this.instructorPayoutService = instructorPayoutService;
        this.adminAuditService = adminAuditService;
    }

    @Transactional(readOnly = true)
    public List<AdminTransactionRecordResponse> getAllTransactions(String type, String status, String search) {
        String typeFilter = (type != null && !type.isBlank()) ? type.trim().toUpperCase(Locale.ROOT) : null;
        String statusFilter = (status != null && !status.isBlank()) ? status.trim().toLowerCase(Locale.ROOT) : null;
        String searchFilter = (search != null && !search.isBlank()) ? search.trim().toLowerCase(Locale.ROOT) : null;

        List<AdminTransactionRecordResponse> records = new ArrayList<>();

        if (typeFilter == null || "PAYMENT".equals(typeFilter)) {
            for (Payment p : paymentRepository.findAll()) {
                records.add(new AdminTransactionRecordResponse(
                        "PAYMENT",
                        p.getId(),
                        p.getOrderId(),
                        p.getStudent() != null ? p.getStudent().getId() : null,
                        p.getStudent() != null ? p.getStudent().getName() : null,
                        p.getStudent() != null ? p.getStudent().getEmail() : null,
                        p.getCourse() != null ? p.getCourse().getId() : null,
                        p.getCourse() != null ? p.getCourse().getTitle() : null,
                        p.getAmount(),
                        p.getCurrency(),
                        p.getStatus(),
                        p.getPaymentMethod(),
                        p.getCreatedAt()
                ));
            }
        }

        if (typeFilter == null || "REFUND".equals(typeFilter)) {
            for (Refund r : refundRepository.findAll()) {
                Payment p = r.getPayment();
                records.add(new AdminTransactionRecordResponse(
                        "REFUND",
                        r.getId(),
                        r.getRazorpayRefundId(),
                        p != null && p.getStudent() != null ? p.getStudent().getId() : null,
                        p != null && p.getStudent() != null ? p.getStudent().getName() : null,
                        p != null && p.getStudent() != null ? p.getStudent().getEmail() : null,
                        p != null && p.getCourse() != null ? p.getCourse().getId() : null,
                        p != null && p.getCourse() != null ? p.getCourse().getTitle() : null,
                        r.getAmount(),
                        p != null ? p.getCurrency() : "INR",
                        r.getStatus(),
                        r.getReason(),
                        r.getCreatedAt()
                ));
            }
        }

        if (typeFilter == null || "PAYOUT".equals(typeFilter)) {
            for (InstructorEarning e : earningRepository.findAll()) {
                records.add(new AdminTransactionRecordResponse(
                        "PAYOUT",
                        e.getId(),
                        "EARNING-" + e.getId(),
                        e.getInstructor() != null ? e.getInstructor().getId() : null,
                        e.getInstructor() != null ? e.getInstructor().getName() : null,
                        e.getInstructor() != null ? e.getInstructor().getEmail() : null,
                        e.getCourse() != null ? e.getCourse().getId() : null,
                        e.getCourse() != null ? e.getCourse().getTitle() : null,
                        e.getNetInstructorEarning(),
                        "INR",
                        e.getPayoutStatus(),
                        "Commission: " + e.getPlatformCommission(),
                        e.getCreatedAt()
                ));
            }
        }

        return records.stream()
                .filter(r -> statusFilter == null || (r.getStatus() != null && r.getStatus().toLowerCase(Locale.ROOT).contains(statusFilter)))
                .filter(r -> searchFilter == null || matchesSearch(r, searchFilter))
                .sorted(Comparator.comparing(AdminTransactionRecordResponse::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    public RefundQueueResponse getExceptionalRefundQueue(User admin, String status, String search, int page, int size) {
        if (exceptionalRefundService == null) {
            throw new IllegalStateException("ExceptionalRefundService is not configured");
        }
        return exceptionalRefundService.queue(admin, status, search, page, size);
    }

    public Map<String, Object> decideExceptionalRefund(
            User admin, String id, String decision, String reason, BigDecimal approvedAmount) {
        if (exceptionalRefundService == null) {
            throw new IllegalStateException("ExceptionalRefundService is not configured");
        }
        Map<String, Object> result = exceptionalRefundService.decide(admin, id, decision, reason, approvedAmount);
        if (adminAuditService != null) {
            adminAuditService.recordLog(admin, "EXCEPTIONAL_REFUND_DECIDED", "REFUND", id,
                    "Refund Exception #" + id, "Decision=" + decision + ", reason=" + reason,
                    null, decision, null);
        }
        return result;
    }

    public Map<String, Object> getPricingPolicy() {
        if (paymentPolicyService == null) {
            throw new IllegalStateException("PaymentPolicyService is not configured");
        }
        return paymentPolicyService.current();
    }

    public Map<String, Object> updatePricingPolicy(User admin, PaymentPolicyUpdateRequest request) {
        if (paymentPolicyService == null) {
            throw new IllegalStateException("PaymentPolicyService is not configured");
        }
        if (request == null) {
            throw new IllegalArgumentException("PaymentPolicyUpdateRequest is required");
        }
        Map<String, Object> updated = paymentPolicyService.update(
                admin, request.commissionRate(), request.taxRate(), request.defaultPrice());
        if (adminAuditService != null) {
            adminAuditService.recordLog(admin, "PRICING_POLICY_UPDATED", "FINANCE_POLICY", "PLATFORM",
                    "Platform Pricing Policy", "Updated commission/tax/defaultPrice policy",
                    null, String.valueOf(updated), null);
        }
        return updated;
    }

    public Map<String, String> settlePayout(User admin, Integer earningId) {
        if (instructorPayoutService == null) {
            throw new IllegalStateException("InstructorPayoutService is not configured");
        }
        instructorPayoutService.settleEarningPayout(admin, earningId);
        if (adminAuditService != null) {
            adminAuditService.recordLog(admin, "PAYOUT_SETTLED", "INSTRUCTOR_EARNING", String.valueOf(earningId),
                    "Earning #" + earningId, "Settled instructor payout", null, "paid", null);
        }
        return Map.of("message", "Payout settled successfully", "earningId", String.valueOf(earningId));
    }

    public Map<String, String> haltPayout(User admin, Integer earningId, String reason) {
        if (instructorPayoutService == null) {
            throw new IllegalStateException("InstructorPayoutService is not configured");
        }
        String effectiveReason = (reason != null && !reason.isBlank()) ? reason.trim() : "Policy review hold";
        instructorPayoutService.haltEarningPayout(admin, earningId, effectiveReason);
        if (adminAuditService != null) {
            adminAuditService.recordLog(admin, "PAYOUT_HALTED", "INSTRUCTOR_EARNING", String.valueOf(earningId),
                    "Earning #" + earningId, "Halted payout: " + effectiveReason, null, "halted", null);
        }
        return Map.of("message", "Payout halted successfully", "earningId", String.valueOf(earningId), "status", "halted");
    }

    public Map<String, String> unhaltPayout(User admin, Integer earningId, String reason) {
        if (instructorPayoutService == null) {
            throw new IllegalStateException("InstructorPayoutService is not configured");
        }
        instructorPayoutService.unhaltEarningPayout(admin, earningId, reason);
        if (adminAuditService != null) {
            adminAuditService.recordLog(admin, "PAYOUT_UNHALTED", "INSTRUCTOR_EARNING", String.valueOf(earningId),
                    "Earning #" + earningId, "Released payout hold: " + reason, "halted", "unpaid", null);
        }
        return Map.of("message", "Payout released back to unpaid status", "earningId", String.valueOf(earningId), "status", "unpaid");
    }

    private boolean matchesSearch(AdminTransactionRecordResponse r, String q) {
        return (r.getReferenceId() != null && r.getReferenceId().toLowerCase(Locale.ROOT).contains(q))
                || (r.getUserName() != null && r.getUserName().toLowerCase(Locale.ROOT).contains(q))
                || (r.getUserEmail() != null && r.getUserEmail().toLowerCase(Locale.ROOT).contains(q))
                || (r.getCourseTitle() != null && r.getCourseTitle().toLowerCase(Locale.ROOT).contains(q));
    }
}
