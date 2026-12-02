package com.olp.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olp.dto.PayoutDetailResponse;
import com.olp.dto.PayoutHistoryItemDto;
import com.olp.dto.PayoutHistoryResponse;
import com.olp.dto.PayoutStatusSummaryDto;
import com.olp.dto.PayoutStatusTimelineEventDto;
import com.olp.entity.InstructorEarning;
import com.olp.entity.InstructorPayout;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.entity.WebhookEvent;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.InstructorEarningRepository;
import com.olp.repository.InstructorPayoutRepository;
import com.olp.repository.UserRepository;
import com.olp.repository.WebhookEventRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Step 62 / FR-I49 — Instructor Payout History, Webhook Status Sync (FR-PG08, FR-PG14),
 * and Active Dispute Hold Representation (DR-PY09).
 */
@Service
public class InstructorPayoutHistoryService {

    public static final Set<String> CANONICAL_STATUSES = Set.of(
            "pending", "successful", "failed", "delayed", "held"
    );

    private static final List<String> TIMELINE_EVENT_TYPES = List.of(
            "payout.settled",
            "payout.pending",
            "payout.processing",
            "payout.successful",
            "payout.failed",
            "payout.delayed",
            "payout.hold",
            "payout.release",
            "chargeback.opened",
            "chargeback.resolved"
    );

    private static final Set<String> ACTIVE_HOLD_EARNING_STATUSES = Set.of(
            "disputed", "disputed_paid", "halted"
    );

    private final InstructorPayoutRepository payoutRepository;
    private final InstructorEarningRepository earningRepository;
    private final WebhookEventRepository webhookEventRepository;
    private final PaymentAuditService paymentAuditService;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    public InstructorPayoutHistoryService(
            InstructorPayoutRepository payoutRepository,
            InstructorEarningRepository earningRepository,
            WebhookEventRepository webhookEventRepository,
            PaymentAuditService paymentAuditService,
            UserRepository userRepository) {
        this.payoutRepository = payoutRepository;
        this.earningRepository = earningRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.paymentAuditService = paymentAuditService;
        this.userRepository = userRepository;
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

    // =========================================================================
    // Write / Sync Hooks (Settlement, Payout Webhooks, Disputes, Admin Holds)
    // =========================================================================

    /**
     * Persists a payout record whenever a withdrawal / settlement completes.
     */
    @Transactional
    public InstructorPayout recordSettledPayout(
            User instructor,
            String gatewayReference,
            BigDecimal netAmount,
            BigDecimal grossRoyalty,
            BigDecimal withholdingAmount,
            BigDecimal refundDebtRecovered,
            String bankName,
            String ifscCode,
            String maskedAccount,
            List<Integer> earningIds) {

        if (instructor == null || gatewayReference == null || gatewayReference.isBlank()) {
            return null;
        }

        Optional<InstructorPayout> existing = payoutRepository.findByGatewayReference(gatewayReference);
        if (existing.isPresent()) {
            return existing.get();
        }

        LocalDateTime now = LocalDateTime.now();
        InstructorPayout payout = new InstructorPayout();
        payout.setInstructor(instructor);
        payout.setGatewayReference(gatewayReference.trim());
        payout.setAmount(scale2(netAmount));
        payout.setGrossRoyalty(scale2(grossRoyalty));
        payout.setWithholdingAmount(scale2(withholdingAmount));
        payout.setRefundDebtRecovered(scale2(refundDebtRecovered));
        payout.setCurrency("INR");
        payout.setStatus("successful");
        payout.setDisputeActive(Boolean.FALSE);
        payout.setBankName(bankName);
        payout.setIfscCode(ifscCode);
        payout.setMaskedAccount(maskedAccount);
        payout.setEarningIdList(earningIds);
        payout.setPayoutDate(now);
        payout.setSettledAt(now);
        return payoutRepository.save(payout);
    }

    /**
     * FR-PG08 / FR-PG14: Updates payout status from a gateway-reference payout webhook
     * (payout.pending, payout.processing, payout.successful, payout.failed, payout.delayed).
     */
    @Transactional
    public void applyPayoutWebhookByReference(
            String gatewayReference,
            String webhookEventType,
            String webhookEventId,
            String reason) {

        InstructorPayout payout = payoutRepository.findByGatewayReferenceForUpdate(gatewayReference)
                .orElseThrow(() -> new IllegalArgumentException("Unknown payout gateway reference."));

        List<InstructorEarning> linkedEarnings = resolveLinkedEarnings(payout.getEarningIdList());
        if (Boolean.TRUE.equals(payout.getDisputeActive()) || hasActiveDisputeOrHold(linkedEarnings)) {
            throw new IllegalStateException("This payout is on hold due to an active dispute.");
        }

        String canonicalStatus = mapWebhookEventToStatus(webhookEventType);
        if ("successful".equals(payout.getStatus())
                && Set.of("pending", "delayed").contains(canonicalStatus)) {
            return; // Monotonic guard: do not downgrade an already settled payout to pending/delayed.
        }

        payout.setStatus(canonicalStatus);
        payout.setLastWebhookEventId(webhookEventId);
        if (reason != null && !reason.isBlank()) {
            payout.setStatusReason(reason.trim());
        } else if ("successful".equals(canonicalStatus)) {
            payout.setStatusReason(null);
        }
        if ("successful".equals(canonicalStatus) && payout.getSettledAt() == null) {
            payout.setSettledAt(LocalDateTime.now());
        }
        payoutRepository.save(payout);

        String earningStatus = mapCanonicalToEarningStatus(canonicalStatus);
        for (InstructorEarning earning : linkedEarnings) {
            if (!ACTIVE_HOLD_EARNING_STATUSES.contains(safeLower(earning.getPayoutStatus()))
                    && !"refunded".equalsIgnoreCase(earning.getPayoutStatus())
                    && !"refunded_paid".equalsIgnoreCase(earning.getPayoutStatus())) {
                earning.setPayoutStatus(earningStatus);
                earningRepository.save(earning);
            }
        }
    }

    /**
     * FR-PG08 / FR-PG14: Synchronizes an order+earning scoped payout webhook into instructor_payouts.
     */
    @Transactional
    public void syncPayoutWebhookForEarning(
            Payment payment,
            int earningId,
            String gatewayReference,
            String webhookEventType,
            String webhookEventId,
            String reason) {

        InstructorEarning earning = earningRepository.findById(earningId).orElse(null);
        if (earning == null) {
            return;
        }

        String canonicalStatus = mapWebhookEventToStatus(webhookEventType);
        InstructorPayout payout = findPayoutForEarning(earning, gatewayReference);

        if (payout == null) {
            payout = new InstructorPayout();
            payout.setInstructor(earning.getInstructor());
            String ref = (gatewayReference != null && !gatewayReference.isBlank())
                    ? gatewayReference.trim()
                    : syntheticEarningReference(payment, earningId);
            payout.setGatewayReference(ref);
            payout.setAmount(scale2(earning.getNetInstructorEarning()));
            payout.setGrossRoyalty(scale2(earning.getNetInstructorEarning()));
            payout.setWithholdingAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            payout.setRefundDebtRecovered(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            payout.setCurrency(payment != null && payment.getCurrency() != null ? payment.getCurrency() : "INR");
            payout.setEarningIdList(List.of(earningId));
            payout.setPayoutDate(LocalDateTime.now());
            payout.setDisputeActive(Boolean.FALSE);
        } else {
            List<Integer> ids = payout.getEarningIdList();
            if (!ids.contains(earningId)) {
                ids.add(earningId);
                payout.setEarningIdList(ids);
            }
            if ("successful".equals(payout.getStatus())
                    && Set.of("pending", "delayed").contains(canonicalStatus)) {
                return;
            }
        }

        if (!Boolean.TRUE.equals(payout.getDisputeActive())) {
            payout.setStatus(canonicalStatus);
        }
        payout.setLastWebhookEventId(webhookEventId);
        if (reason != null && !reason.isBlank()) {
            payout.setStatusReason(reason.trim());
        } else if ("successful".equals(canonicalStatus)) {
            payout.setStatusReason(null);
        }
        if ("successful".equals(canonicalStatus) && payout.getSettledAt() == null) {
            payout.setSettledAt(LocalDateTime.now());
        }
        payoutRepository.save(payout);
    }

    /**
     * DR-PY09: Places linked payouts into the "held" state when a chargeback/dispute opens,
     * and releases/updates them when resolved.
     */
    @Transactional
    public void applyDisputeState(
            Payment payment,
            boolean disputeOpened,
            String outcome,
            String webhookEventId,
            String reason) {

        if (payment == null) {
            return;
        }
        List<InstructorEarning> paymentEarnings = earningRepository.findByPaymentId(payment.getId());
        if (paymentEarnings.isEmpty()) {
            return;
        }

        Set<Integer> affectedEarningIds = new HashSet<>();
        Set<Integer> instructorIds = new HashSet<>();
        for (InstructorEarning earning : paymentEarnings) {
            affectedEarningIds.add(earning.getId());
            if (earning.getInstructor() != null) {
                instructorIds.add(earning.getInstructor().getId());
            }
        }

        for (Integer instructorId : instructorIds) {
            List<InstructorPayout> instructorPayouts = payoutRepository.findByInstructorIdOrderByPayoutDateDesc(instructorId);
            for (InstructorPayout payout : instructorPayouts) {
                List<Integer> payoutEarningIds = payout.getEarningIdList();
                boolean overlaps = payoutEarningIds.stream().anyMatch(affectedEarningIds::contains);
                if (!overlaps) {
                    continue;
                }

                if (disputeOpened) {
                    if (!Boolean.TRUE.equals(payout.getDisputeActive()) && !"held".equals(payout.getStatus())) {
                        payout.setPreHoldStatus(payout.getStatus());
                    }
                    payout.setDisputeActive(Boolean.TRUE);
                    payout.setStatus("held");
                    payout.setHeldAt(LocalDateTime.now());
                    payout.setDisputeReason(
                            (reason != null && !reason.isBlank())
                                    ? reason.trim()
                                    : "Active payment dispute on order " + payment.getOrderId()
                    );
                    payout.setLastWebhookEventId(webhookEventId);
                    payoutRepository.save(payout);
                } else {
                    List<InstructorEarning> allLinked = resolveLinkedEarnings(payoutEarningIds);
                    if (hasActiveDisputeOrHold(allLinked)) {
                        // Another earning in the same payout batch is still disputed/halted.
                        payout.setLastWebhookEventId(webhookEventId);
                        payoutRepository.save(payout);
                        continue;
                    }
                    String previous = payout.getPreHoldStatus();
                    payout.setDisputeActive(Boolean.FALSE);
                    payout.setDisputeReason(null);
                    payout.setHeldAt(null);
                    payout.setPreHoldStatus(null);
                    payout.setLastWebhookEventId(webhookEventId);
                    if ("won".equalsIgnoreCase(outcome)) {
                        payout.setStatus(previous != null && !"held".equals(previous) ? previous : "successful");
                        payout.setStatusReason("Dispute resolved in instructor/platform favor");
                    } else {
                        if ("successful".equals(previous)) {
                            payout.setStatus("successful");
                            payout.setStatusReason("Dispute lost — chargeback adjustment recorded");
                        } else {
                            payout.setStatus("failed");
                            payout.setStatusReason("Dispute lost — payout reversed");
                        }
                    }
                    payoutRepository.save(payout);
                }
            }
        }
    }

    /**
     * DR-PY09: Syncs admin hold / release actions on an earning into any linked payout record.
     */
    @Transactional
    public void applyAdminHoldState(InstructorEarning earning, boolean halted, String reason) {
        if (earning == null || earning.getInstructor() == null) {
            return;
        }
        List<InstructorPayout> instructorPayouts =
                payoutRepository.findByInstructorIdOrderByPayoutDateDesc(earning.getInstructor().getId());
        for (InstructorPayout payout : instructorPayouts) {
            List<Integer> payoutEarningIds = payout.getEarningIdList();
            if (!payoutEarningIds.contains(earning.getId())) {
                continue;
            }
            if (halted) {
                if (!Boolean.TRUE.equals(payout.getDisputeActive()) && !"held".equals(payout.getStatus())) {
                    payout.setPreHoldStatus(payout.getStatus());
                }
                payout.setDisputeActive(Boolean.TRUE);
                payout.setStatus("held");
                payout.setHeldAt(LocalDateTime.now());
                payout.setDisputeReason(
                        (reason != null && !reason.isBlank())
                                ? reason.trim()
                                : "Payout held pending administrative dispute review"
                );
                payoutRepository.save(payout);
            } else {
                List<InstructorEarning> allLinked = resolveLinkedEarnings(payoutEarningIds);
                if (!hasActiveDisputeOrHold(allLinked)) {
                    String previous = payout.getPreHoldStatus();
                    payout.setDisputeActive(Boolean.FALSE);
                    payout.setDisputeReason(null);
                    payout.setHeldAt(null);
                    payout.setPreHoldStatus(null);
                    payout.setStatus(previous != null && !"held".equals(previous) ? previous : "pending");
                    if (reason != null && !reason.isBlank()) {
                        payout.setStatusReason("Hold released: " + reason.trim());
                    }
                    payoutRepository.save(payout);
                }
            }
        }
    }

    // =========================================================================
    // Read / Query Endpoints (FR-I49 Dashboard & Drill-down)
    // =========================================================================

    /**
     * Returns paginated payout history with date, amount, canonical status
     * (pending, successful, failed, delayed, held), gateway reference, and summary totals.
     */
    @Transactional(readOnly = true)
    public PayoutHistoryResponse getPayoutHistory(
            User currentUser,
            Integer requestedInstructorId,
            String statusFilter,
            String startDateStr,
            String endDateStr,
            String search,
            int page,
            int size) {

        requireInstructorOrAdmin(currentUser);
        if (page < 0 || page > 1000000 || size < 1 || size > 200) {
            throw new IllegalArgumentException("Choose page >= 0 and size between 1 and 200.");
        }

        Integer scopedInstructorId = resolveScopedInstructorId(currentUser, requestedInstructorId);
        String normalizedStatusFilter = normalizeStatusFilter(statusFilter);
        LocalDateTime startDate = parseStartDate(startDateStr);
        LocalDateTime endDate = parseEndDate(endDateStr);
        if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("endDate cannot be earlier than startDate.");
        }
        String cleanSearch = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);

        List<PayoutHistoryItemDto> allItems = buildReconciledPayoutItems(scopedInstructorId);

        // Apply date and search filters before computing status tab counters so summary reflects active window.
        List<PayoutHistoryItemDto> windowItems = allItems.stream()
                .filter(item -> matchesDateRange(item, startDate, endDate))
                .filter(item -> matchesSearch(item, cleanSearch))
                .toList();

        PayoutStatusSummaryDto summary = computeSummary(windowItems, scopedInstructorId);

        List<PayoutHistoryItemDto> filtered = windowItems.stream()
                .filter(item -> "ALL".equals(normalizedStatusFilter)
                        || normalizedStatusFilter.equalsIgnoreCase(item.getStatus()))
                .sorted(Comparator
                        .comparing(PayoutHistoryItemDto::getPayoutDate, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(PayoutHistoryItemDto::getGatewayReference, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        long totalElements = filtered.size();
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        int fromIndex = Math.min(page * size, filtered.size());
        int toIndex = Math.min(fromIndex + size, filtered.size());
        List<PayoutHistoryItemDto> pageItems = filtered.subList(fromIndex, toIndex);

        PayoutHistoryResponse response = new PayoutHistoryResponse();
        response.setInstructorId(scopedInstructorId);
        response.setInstructorName(resolveScopeDisplayName(currentUser, scopedInstructorId));
        response.setCurrency("INR");
        response.setStatusFilter(normalizedStatusFilter);
        response.setStartDate(startDate);
        response.setEndDate(endDate);
        response.setSearch(search == null || search.isBlank() ? null : search.trim());
        response.setSummary(summary);
        response.setPayouts(pageItems);
        response.setPage(page);
        response.setSize(size);
        response.setTotalElements(totalElements);
        response.setTotalPages(totalPages);
        response.setGeneratedAt(LocalDateTime.now());
        return response;
    }

    /**
     * Returns status counts and amounts across all payouts for the authenticated instructor (or admin scope).
     */
    @Transactional(readOnly = true)
    public PayoutStatusSummaryDto getPayoutStatusSummary(User currentUser, Integer requestedInstructorId) {
        requireInstructorOrAdmin(currentUser);
        Integer scopedInstructorId = resolveScopedInstructorId(currentUser, requestedInstructorId);
        List<PayoutHistoryItemDto> allItems = buildReconciledPayoutItems(scopedInstructorId);
        return computeSummary(allItems, scopedInstructorId);
    }

    /**
     * Returns detailed payout information and its webhook/dispute status transition timeline.
     */
    @Transactional(readOnly = true)
    public PayoutDetailResponse getPayoutDetail(User currentUser, String gatewayReference) {
        requireInstructorOrAdmin(currentUser);
        if (gatewayReference == null || gatewayReference.isBlank()) {
            throw new IllegalArgumentException("Gateway reference is required.");
        }
        String trimmedRef = gatewayReference.trim();

        boolean isAdmin = "admin".equalsIgnoreCase(currentUser.getRole());
        Integer scopedInstructorId = isAdmin ? null : currentUser.getId();
        List<PayoutHistoryItemDto> allItems = buildReconciledPayoutItems(scopedInstructorId);

        PayoutHistoryItemDto matched = allItems.stream()
                .filter(item -> trimmedRef.equalsIgnoreCase(item.getGatewayReference()))
                .findFirst()
                .orElse(null);

        if (matched == null) {
            // Check whether it exists for another instructor so we return 403 instead of leaking or 404.
            if (!isAdmin && payoutRepository.findByGatewayReference(trimmedRef).isPresent()) {
                throw new AccessDeniedException("You do not have access to this payout record.");
            }
            throw new ResourceNotFoundException("Payout not found for gateway reference: " + trimmedRef);
        }

        List<PayoutStatusTimelineEventDto> timeline = buildTimeline(matched);
        return new PayoutDetailResponse(matched, timeline);
    }

    // =========================================================================
    // Internal Reconciliation & Mapping Helpers
    // =========================================================================

    private List<PayoutHistoryItemDto> buildReconciledPayoutItems(Integer scopedInstructorId) {
        List<InstructorEarning> scopedEarnings = scopedInstructorId == null
                ? earningRepository.findAll()
                : earningRepository.findByInstructorIdOrderByCreatedAtDesc(scopedInstructorId);

        Map<Integer, InstructorEarning> earningsById = new HashMap<>();
        for (InstructorEarning earning : scopedEarnings) {
            earningsById.put(earning.getId(), earning);
        }

        Map<Integer, String> holdReasonsByEarningId = loadLatestAdminHoldReasons();

        List<InstructorPayout> persistedPayouts = scopedInstructorId == null
                ? payoutRepository.findAllOrderByPayoutDateDesc()
                : payoutRepository.findByInstructorIdOrderByPayoutDateDesc(scopedInstructorId);

        List<PayoutHistoryItemDto> items = new ArrayList<>();
        Set<String> seenReferences = new HashSet<>();
        Set<Integer> coveredEarningIds = new HashSet<>();

        // 1. Primary source: instructor_payouts table
        for (InstructorPayout payout : persistedPayouts) {
            List<Integer> earningIds = payout.getEarningIdList();
            coveredEarningIds.addAll(earningIds);
            if (payout.getGatewayReference() != null) {
                seenReferences.add(payout.getGatewayReference().toLowerCase(Locale.ROOT));
            }
            items.add(toDtoFromPayout(payout, earningIds, earningsById, holdReasonsByEarningId));
        }

        // 2. Backwards-compatible legacy audit source: payout.settled events not yet in instructor_payouts
        List<Map<String, Object>> settledAuditRows = paymentAuditService.list("payout.settled");
        for (Map<String, Object> row : settledAuditRows) {
            Integer rowInstructorId = parseInteger(row.get("instructorId"));
            if (scopedInstructorId != null && !Objects.equals(scopedInstructorId, rowInstructorId)) {
                continue;
            }
            String ref = stringOrNull(row.get("reference"));
            if (ref == null || ref.isBlank()) {
                ref = stringOrNull(row.get("eventId"));
            }
            if (ref != null && seenReferences.contains(ref.toLowerCase(Locale.ROOT))) {
                continue;
            }
            if (ref != null) {
                seenReferences.add(ref.toLowerCase(Locale.ROOT));
            }
            List<Integer> earningIds = parseIntegerList(row.get("earningIds"));
            coveredEarningIds.addAll(earningIds);
            items.add(toDtoFromLegacyAudit(row, ref, rowInstructorId, earningIds, earningsById, holdReasonsByEarningId));
        }

        // 3. Live earning-level payouts not covered by a batch payout record
        //    (e.g., webhook-updated pending/failed/delayed, admin-settled, or active DR-PY09 dispute/hold)
        for (InstructorEarning earning : scopedEarnings) {
            if (coveredEarningIds.contains(earning.getId())) {
                continue;
            }
            String rawStatus = safeLower(earning.getPayoutStatus());
            boolean paymentDisputed = earning.getPayment() != null
                    && "disputed".equalsIgnoreCase(earning.getPayment().getStatus());
            boolean isTrackablePayoutState = paymentDisputed
                    || Set.of("processing", "pending", "paid", "failed", "delayed", "halted", "disputed", "disputed_paid")
                    .contains(rawStatus);
            if (!isTrackablePayoutState) {
                continue;
            }
            String ref = syntheticEarningReference(earning.getPayment(), earning.getId());
            if (seenReferences.contains(ref.toLowerCase(Locale.ROOT))) {
                continue;
            }
            seenReferences.add(ref.toLowerCase(Locale.ROOT));
            items.add(toDtoFromEarning(earning, ref, holdReasonsByEarningId));
        }

        return items;
    }

    private PayoutHistoryItemDto toDtoFromPayout(
            InstructorPayout payout,
            List<Integer> earningIds,
            Map<Integer, InstructorEarning> earningsById,
            Map<Integer, String> holdReasonsByEarningId) {

        PayoutHistoryItemDto dto = new PayoutHistoryItemDto();
        dto.setPayoutId(payout.getId());
        if (payout.getInstructor() != null) {
            dto.setInstructorId(payout.getInstructor().getId());
            dto.setInstructorName(payout.getInstructor().getName());
        }
        dto.setPayoutDate(payout.getPayoutDate());
        dto.setSettledAt(payout.getSettledAt());
        dto.setUpdatedAt(payout.getUpdatedAt());
        dto.setAmount(scale2(payout.getAmount()));
        dto.setGrossRoyalty(scale2(payout.getGrossRoyalty()));
        dto.setWithholdingAmount(scale2(payout.getWithholdingAmount()));
        dto.setRefundDebtRecovered(scale2(payout.getRefundDebtRecovered()));
        dto.setCurrency(payout.getCurrency() != null ? payout.getCurrency() : "INR");
        dto.setGatewayReference(payout.getGatewayReference());
        dto.setLastWebhookEventId(payout.getLastWebhookEventId());
        dto.setBankName(payout.getBankName());
        dto.setIfscCode(payout.getIfscCode());
        dto.setMaskedAccount(payout.getMaskedAccount());
        dto.setStatusReason(payout.getStatusReason());
        dto.setEarningIds(earningIds);
        dto.setCourseTitles(extractCourseTitles(earningIds, earningsById));
        dto.setSource("PAYOUT_RECORD");

        String underlying = normalizeStatus(
                payout.getPreHoldStatus() != null ? payout.getPreHoldStatus() : payout.getStatus()
        );
        DisputeOverlay overlay = evaluateLiveDisputeOverlay(
                Boolean.TRUE.equals(payout.getDisputeActive()),
                payout.getDisputeReason(),
                earningIds,
                earningsById,
                holdReasonsByEarningId
        );

        dto.setUnderlyingStatus(underlying);
        dto.setDisputeActive(overlay.active());
        if (overlay.active()) {
            dto.setStatus("held");
            dto.setHoldReason(overlay.reason());
        } else {
            dto.setStatus(normalizeStatus(payout.getStatus()));
            dto.setHoldReason(null);
        }
        return dto;
    }

    private PayoutHistoryItemDto toDtoFromLegacyAudit(
            Map<String, Object> row,
            String gatewayReference,
            Integer instructorId,
            List<Integer> earningIds,
            Map<Integer, InstructorEarning> earningsById,
            Map<Integer, String> holdReasonsByEarningId) {

        PayoutHistoryItemDto dto = new PayoutHistoryItemDto();
        dto.setInstructorId(instructorId);
        dto.setInstructorName(resolveInstructorName(instructorId, earningIds, earningsById));
        LocalDateTime recordedAt = parseDateTimeOrNull(stringOrNull(row.get("recordedAt")));
        dto.setPayoutDate(recordedAt);
        dto.setSettledAt(recordedAt);
        dto.setUpdatedAt(recordedAt);
        BigDecimal net = parseBigDecimal(row.get("amount"));
        BigDecimal gross = row.containsKey("grossRoyalty") ? parseBigDecimal(row.get("grossRoyalty")) : net;
        dto.setAmount(scale2(net));
        dto.setGrossRoyalty(scale2(gross));
        dto.setWithholdingAmount(scale2(parseBigDecimal(row.get("withholdingAmount"))));
        dto.setRefundDebtRecovered(scale2(parseBigDecimal(row.get("refundDebtRecovered"))));
        dto.setCurrency("INR");
        dto.setGatewayReference(gatewayReference);
        dto.setBankName(stringOrNull(row.get("bankName")));
        dto.setIfscCode(stringOrNull(row.get("ifscCode")));
        dto.setMaskedAccount(stringOrNull(row.get("account")));
        dto.setEarningIds(earningIds);
        dto.setCourseTitles(extractCourseTitles(earningIds, earningsById));
        dto.setSource("LEGACY_AUDIT");

        String underlying = normalizeStatus(stringOrNull(row.get("status")));
        DisputeOverlay overlay = evaluateLiveDisputeOverlay(
                false, null, earningIds, earningsById, holdReasonsByEarningId
        );
        dto.setUnderlyingStatus(underlying);
        dto.setDisputeActive(overlay.active());
        if (overlay.active()) {
            dto.setStatus("held");
            dto.setHoldReason(overlay.reason());
        } else {
            dto.setStatus(underlying);
            dto.setHoldReason(null);
        }
        return dto;
    }

    private PayoutHistoryItemDto toDtoFromEarning(
            InstructorEarning earning,
            String gatewayReference,
            Map<Integer, String> holdReasonsByEarningId) {

        PayoutHistoryItemDto dto = new PayoutHistoryItemDto();
        if (earning.getInstructor() != null) {
            dto.setInstructorId(earning.getInstructor().getId());
            dto.setInstructorName(earning.getInstructor().getName());
        }
        dto.setPayoutDate(earning.getCreatedAt());
        dto.setUpdatedAt(earning.getCreatedAt());
        dto.setAmount(scale2(earning.getNetInstructorEarning()));
        dto.setGrossRoyalty(scale2(earning.getNetInstructorEarning()));
        dto.setWithholdingAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        dto.setRefundDebtRecovered(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        dto.setCurrency(earning.getPayment() != null && earning.getPayment().getCurrency() != null
                ? earning.getPayment().getCurrency() : "INR");
        dto.setGatewayReference(gatewayReference);
        dto.setEarningIds(List.of(earning.getId()));
        dto.setCourseTitles(earning.getCourse() != null && earning.getCourse().getTitle() != null
                ? List.of(earning.getCourse().getTitle()) : List.of());
        dto.setSource("EARNING_LEDGER");

        String rawStatus = safeLower(earning.getPayoutStatus());
        boolean paymentDisputed = earning.getPayment() != null
                && "disputed".equalsIgnoreCase(earning.getPayment().getStatus());
        boolean held = paymentDisputed || ACTIVE_HOLD_EARNING_STATUSES.contains(rawStatus);

        if ("paid".equals(rawStatus)) {
            dto.setSettledAt(earning.getCreatedAt());
        }
        String underlying = "disputed_paid".equals(rawStatus)
                ? "successful"
                : ("disputed".equals(rawStatus) || "halted".equals(rawStatus) ? "pending" : normalizeStatus(rawStatus));

        dto.setUnderlyingStatus(underlying);
        dto.setDisputeActive(held);
        if (held) {
            dto.setStatus("held");
            String reason = holdReasonsByEarningId.get(earning.getId());
            if (reason == null || reason.isBlank()) {
                String orderId = earning.getPayment() != null ? earning.getPayment().getOrderId() : "";
                reason = paymentDisputed || rawStatus.startsWith("disputed")
                        ? "Active payment dispute on order " + orderId
                        : "Payout held pending dispute or policy review";
            }
            dto.setHoldReason(reason);
        } else {
            dto.setStatus(normalizeStatus(rawStatus));
        }
        return dto;
    }

    private DisputeOverlay evaluateLiveDisputeOverlay(
            boolean storedDisputeActive,
            String storedDisputeReason,
            List<Integer> earningIds,
            Map<Integer, InstructorEarning> earningsById,
            Map<Integer, String> holdReasonsByEarningId) {

        if (storedDisputeActive) {
            String reason = (storedDisputeReason != null && !storedDisputeReason.isBlank())
                    ? storedDisputeReason
                    : "Active payment dispute hold";
            return new DisputeOverlay(true, reason);
        }

        for (Integer earningId : earningIds) {
            InstructorEarning earning = earningsById.get(earningId);
            if (earning == null) {
                continue;
            }
            String rawStatus = safeLower(earning.getPayoutStatus());
            boolean paymentDisputed = earning.getPayment() != null
                    && "disputed".equalsIgnoreCase(earning.getPayment().getStatus());
            if (paymentDisputed || ACTIVE_HOLD_EARNING_STATUSES.contains(rawStatus)) {
                String reason = holdReasonsByEarningId.get(earningId);
                if (reason == null || reason.isBlank()) {
                    String orderId = earning.getPayment() != null ? earning.getPayment().getOrderId() : "";
                    reason = paymentDisputed || rawStatus.startsWith("disputed")
                            ? "Active payment dispute on order " + orderId
                            : "Payout held pending dispute or policy review";
                }
                return new DisputeOverlay(true, reason);
            }
        }
        return new DisputeOverlay(false, null);
    }

    private PayoutStatusSummaryDto computeSummary(List<PayoutHistoryItemDto> items, Integer scopedInstructorId) {
        PayoutStatusSummaryDto summary = new PayoutStatusSummaryDto();
        summary.setTotalPayoutsCount(items.size());

        BigDecimal pendingAmt = BigDecimal.ZERO;
        BigDecimal successfulAmt = BigDecimal.ZERO;
        BigDecimal failedAmt = BigDecimal.ZERO;
        BigDecimal delayedAmt = BigDecimal.ZERO;
        BigDecimal heldAmt = BigDecimal.ZERO;

        for (PayoutHistoryItemDto item : items) {
            BigDecimal amount = item.getAmount() == null ? BigDecimal.ZERO : item.getAmount();
            String status = safeLower(item.getStatus());
            if (item.isDisputeActive() || "held".equals(status)) {
                summary.setHeldCount(summary.getHeldCount() + 1);
                summary.setActiveDisputesCount(summary.getActiveDisputesCount() + 1);
                heldAmt = heldAmt.add(amount);
            } else {
                switch (status) {
                    case "successful" -> {
                        summary.setSuccessfulCount(summary.getSuccessfulCount() + 1);
                        successfulAmt = successfulAmt.add(amount);
                    }
                    case "failed" -> {
                        summary.setFailedCount(summary.getFailedCount() + 1);
                        failedAmt = failedAmt.add(amount);
                    }
                    case "delayed" -> {
                        summary.setDelayedCount(summary.getDelayedCount() + 1);
                        delayedAmt = delayedAmt.add(amount);
                    }
                    default -> {
                        summary.setPendingCount(summary.getPendingCount() + 1);
                        pendingAmt = pendingAmt.add(amount);
                    }
                }
            }
        }

        summary.setPendingAmount(scale2(pendingAmt));
        summary.setSuccessfulAmount(scale2(successfulAmt));
        summary.setFailedAmount(scale2(failedAmt));
        summary.setDelayedAmount(scale2(delayedAmt));
        summary.setHeldAmount(scale2(heldAmt));

        InstructorEarningRepository.EarningsTotals totals = earningRepository.summarize(scopedInstructorId);
        summary.setAvailableUnpaidBalance(totals != null && totals.getUnpaid() != null
                ? scale2(totals.getUnpaid())
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));

        return summary;
    }

    private List<PayoutStatusTimelineEventDto> buildTimeline(PayoutHistoryItemDto payout) {
        Set<Integer> targetEarningIds = new HashSet<>(
                payout.getEarningIds() == null ? List.of() : payout.getEarningIds()
        );
        Set<String> targetOrderIds = new HashSet<>();
        if (!targetEarningIds.isEmpty()) {
            for (InstructorEarning earning : earningRepository.findAllById(targetEarningIds)) {
                if (earning.getPayment() != null && earning.getPayment().getOrderId() != null) {
                    targetOrderIds.add(earning.getPayment().getOrderId());
                }
            }
        }
        String targetRef = payout.getGatewayReference();

        List<WebhookEvent> events = webhookEventRepository.findByEventTypeInOrderByProcessedAtDesc(TIMELINE_EVENT_TYPES);
        List<PayoutStatusTimelineEventDto> timeline = new ArrayList<>();

        for (WebhookEvent event : events) {
            if (!eventMatchesPayout(event, targetRef, targetEarningIds, targetOrderIds)) {
                continue;
            }
            String mapped = mapTimelineEventStatus(event.getEventType(), event.getPayload());
            String detail = extractTimelineDetail(event.getEventType(), event.getPayload());
            timeline.add(new PayoutStatusTimelineEventDto(
                    event.getEventId(),
                    event.getEventType(),
                    mapped,
                    detail,
                    event.getProcessedAt()
            ));
        }

        timeline.sort(Comparator.comparing(
                PayoutStatusTimelineEventDto::getOccurredAt,
                Comparator.nullsLast(Comparator.naturalOrder())
        ));
        return timeline;
    }

    private boolean eventMatchesPayout(
            WebhookEvent event,
            String targetRef,
            Set<Integer> targetEarningIds,
            Set<String> targetOrderIds) {

        if (targetRef != null && targetRef.equalsIgnoreCase(event.getEventId())) {
            return true;
        }
        if (event.getPayload() == null || event.getPayload().isBlank()) {
            return false;
        }
        try {
            JsonNode node = objectMapper.readTree(event.getPayload());
            String ref = firstNonBlank(
                    node.path("reference").asText(null),
                    node.path("gateway_reference").asText(null),
                    node.path("payout_reference").asText(null)
            );
            if (targetRef != null && ref != null && targetRef.equalsIgnoreCase(ref)) {
                return true;
            }
            int earningId = node.path("earning_id").asInt(-1);
            if (earningId > 0 && targetEarningIds.contains(earningId)) {
                return true;
            }
            int camelEarningId = node.path("earningId").asInt(-1);
            if (camelEarningId > 0 && targetEarningIds.contains(camelEarningId)) {
                return true;
            }
            JsonNode earningIdsNode = node.path("earningIds");
            if (earningIdsNode.isArray()) {
                for (JsonNode elem : earningIdsNode) {
                    if (elem.isInt() && targetEarningIds.contains(elem.asInt())) {
                        return true;
                    }
                }
            }
            String orderId = firstNonBlank(node.path("order_id").asText(null), node.path("orderId").asText(null));
            return orderId != null && targetOrderIds.contains(orderId);
        } catch (Exception ex) {
            return false;
        }
    }

    private String mapTimelineEventStatus(String eventType, String payload) {
        if (eventType == null) {
            return "pending";
        }
        return switch (eventType) {
            case "payout.settled", "payout.successful" -> "successful";
            case "payout.pending", "payout.processing" -> "pending";
            case "payout.failed" -> "failed";
            case "payout.delayed" -> "delayed";
            case "payout.hold", "chargeback.opened" -> "held";
            case "payout.release" -> "pending";
            case "chargeback.resolved" -> {
                String outcome = readJsonField(payload, "outcome");
                yield "won".equalsIgnoreCase(outcome) ? "successful" : "failed";
            }
            default -> "pending";
        };
    }

    private String extractTimelineDetail(String eventType, String payload) {
        String reason = readJsonField(payload, "reason");
        if (reason != null && !reason.isBlank()) {
            return reason;
        }
        if ("chargeback.resolved".equals(eventType)) {
            String outcome = readJsonField(payload, "outcome");
            return "Chargeback resolved (" + (outcome == null ? "unknown" : outcome) + ")";
        }
        return switch (eventType) {
            case "payout.settled" -> "Payout transfer initiated and settled";
            case "payout.pending", "payout.processing" -> "Gateway processing payout transfer";
            case "payout.successful" -> "Gateway confirmed payout settlement";
            case "payout.failed" -> "Gateway reported payout failure";
            case "payout.delayed" -> "Gateway reported payout delay";
            case "payout.hold" -> "Payout placed on hold";
            case "payout.release" -> "Payout hold released";
            case "chargeback.opened" -> "Payment dispute opened — payout held (DR-PY09)";
            default -> eventType;
        };
    }

    private String readJsonField(String payload, String field) {
        if (payload == null || payload.isBlank()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(payload);
            String val = node.path(field).asText(null);
            return (val == null || val.isBlank()) ? null : val;
        } catch (Exception ex) {
            return null;
        }
    }

    private Map<Integer, String> loadLatestAdminHoldReasons() {
        Map<Integer, String> reasons = new HashMap<>();
        List<Map<String, Object>> holds = paymentAuditService.list("payout.hold");
        for (Map<String, Object> hold : holds) {
            Integer earningId = parseInteger(hold.get("earningId"));
            String reason = stringOrNull(hold.get("reason"));
            if (earningId != null && reason != null && !reason.isBlank()) {
                reasons.put(earningId, reason);
            }
        }
        return reasons;
    }

    private InstructorPayout findPayoutForEarning(InstructorEarning earning, String gatewayReference) {
        if (gatewayReference != null && !gatewayReference.isBlank()) {
            Optional<InstructorPayout> byRef = payoutRepository.findByGatewayReferenceForUpdate(gatewayReference.trim());
            if (byRef.isPresent()) {
                return byRef.get();
            }
        }
        if (earning.getInstructor() == null) {
            return null;
        }
        List<InstructorPayout> instructorPayouts =
                payoutRepository.findByInstructorIdOrderByPayoutDateDesc(earning.getInstructor().getId());
        for (InstructorPayout candidate : instructorPayouts) {
            if (candidate.getEarningIdList().contains(earning.getId())) {
                return candidate;
            }
        }
        return null;
    }

    private List<InstructorEarning> resolveLinkedEarnings(List<Integer> earningIds) {
        if (earningIds == null || earningIds.isEmpty()) {
            return List.of();
        }
        return earningRepository.findAllById(earningIds);
    }

    private boolean hasActiveDisputeOrHold(List<InstructorEarning> earnings) {
        for (InstructorEarning earning : earnings) {
            if (earning == null) {
                continue;
            }
            if (ACTIVE_HOLD_EARNING_STATUSES.contains(safeLower(earning.getPayoutStatus()))) {
                return true;
            }
            if (earning.getPayment() != null && "disputed".equalsIgnoreCase(earning.getPayment().getStatus())) {
                return true;
            }
        }
        return false;
    }

    public static String mapWebhookEventToStatus(String webhookEventType) {
        if (webhookEventType == null) {
            throw new IllegalArgumentException("Webhook event type is required.");
        }
        return switch (webhookEventType) {
            case "payout.pending", "payout.processing" -> "pending";
            case "payout.successful" -> "successful";
            case "payout.failed" -> "failed";
            case "payout.delayed" -> "delayed";
            default -> throw new IllegalArgumentException("Unsupported payout webhook event: " + webhookEventType);
        };
    }

    public static String mapCanonicalToEarningStatus(String canonicalStatus) {
        return switch (safeLower(canonicalStatus)) {
            case "successful" -> "paid";
            case "failed" -> "failed";
            case "delayed" -> "delayed";
            case "held" -> "halted";
            default -> "processing";
        };
    }

    public static String normalizeStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return "pending";
        }
        return switch (rawStatus.trim().toLowerCase(Locale.ROOT)) {
            case "paid", "settled", "successful", "success", "completed" -> "successful";
            case "pending", "processing", "queued", "initiated", "unpaid" -> "pending";
            case "failed", "reversed", "rejected" -> "failed";
            case "delayed" -> "delayed";
            case "held", "halted", "disputed", "disputed_paid", "on_hold" -> "held";
            default -> "pending";
        };
    }

    private String normalizeStatusFilter(String statusFilter) {
        if (statusFilter == null || statusFilter.isBlank() || "ALL".equalsIgnoreCase(statusFilter.trim())) {
            return "ALL";
        }
        String lower = statusFilter.trim().toLowerCase(Locale.ROOT);
        if (!CANONICAL_STATUSES.contains(lower)) {
            throw new IllegalArgumentException(
                    "Invalid status filter. Allowed values: ALL, pending, successful, failed, delayed, held.");
        }
        return lower;
    }

    private void requireInstructorOrAdmin(User user) {
        if (user == null || (!"instructor".equalsIgnoreCase(user.getRole()) && !"admin".equalsIgnoreCase(user.getRole()))) {
            throw new AccessDeniedException("Instructor or Administrator role required.");
        }
    }

    private Integer resolveScopedInstructorId(User currentUser, Integer requestedInstructorId) {
        boolean isAdmin = "admin".equalsIgnoreCase(currentUser.getRole());
        if (isAdmin) {
            return requestedInstructorId;
        }
        if (requestedInstructorId != null && !Objects.equals(requestedInstructorId, currentUser.getId())) {
            throw new AccessDeniedException("Instructors may only view their own payout history.");
        }
        return currentUser.getId();
    }

    private String resolveScopeDisplayName(User currentUser, Integer scopedInstructorId) {
        if (scopedInstructorId == null) {
            return "All Instructors";
        }
        if (Objects.equals(currentUser.getId(), scopedInstructorId)) {
            return currentUser.getName();
        }
        return userRepository.findById(scopedInstructorId)
                .map(User::getName)
                .orElse("Instructor #" + scopedInstructorId);
    }

    private String resolveInstructorName(
            Integer instructorId,
            List<Integer> earningIds,
            Map<Integer, InstructorEarning> earningsById) {

        for (Integer earningId : earningIds) {
            InstructorEarning earning = earningsById.get(earningId);
            if (earning != null && earning.getInstructor() != null && earning.getInstructor().getName() != null) {
                return earning.getInstructor().getName();
            }
        }
        if (instructorId != null) {
            return userRepository.findById(instructorId)
                    .map(User::getName)
                    .orElse("Instructor #" + instructorId);
        }
        return "Instructor";
    }

    private List<String> extractCourseTitles(List<Integer> earningIds, Map<Integer, InstructorEarning> earningsById) {
        Set<String> titles = new LinkedHashSet<>();
        for (Integer earningId : earningIds) {
            InstructorEarning earning = earningsById.get(earningId);
            if (earning != null && earning.getCourse() != null && earning.getCourse().getTitle() != null) {
                titles.add(earning.getCourse().getTitle());
            }
        }
        return new ArrayList<>(titles);
    }

    private boolean matchesDateRange(PayoutHistoryItemDto item, LocalDateTime startDate, LocalDateTime endDate) {
        LocalDateTime date = item.getPayoutDate();
        if (date == null) {
            return startDate == null && endDate == null;
        }
        if (startDate != null && date.isBefore(startDate)) {
            return false;
        }
        return endDate == null || !date.isAfter(endDate);
    }

    private boolean matchesSearch(PayoutHistoryItemDto item, String searchLower) {
        if (searchLower.isEmpty()) {
            return true;
        }
        if (containsIgnoreCase(item.getGatewayReference(), searchLower)
                || containsIgnoreCase(item.getBankName(), searchLower)
                || containsIgnoreCase(item.getMaskedAccount(), searchLower)
                || containsIgnoreCase(item.getStatusReason(), searchLower)
                || containsIgnoreCase(item.getHoldReason(), searchLower)
                || containsIgnoreCase(item.getInstructorName(), searchLower)) {
            return true;
        }
        if (item.getCourseTitles() != null) {
            for (String title : item.getCourseTitles()) {
                if (containsIgnoreCase(title, searchLower)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean containsIgnoreCase(String value, String needleLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needleLower);
    }

    private LocalDateTime parseStartDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            if (raw.contains("T")) {
                return LocalDateTime.parse(raw.trim());
            }
            return LocalDate.parse(raw.trim()).atStartOfDay();
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Invalid startDate format. Use ISO date (YYYY-MM-DD) or ISO datetime.");
        }
    }

    private LocalDateTime parseEndDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            if (raw.contains("T")) {
                return LocalDateTime.parse(raw.trim());
            }
            return LocalDate.parse(raw.trim()).atTime(LocalTime.MAX);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Invalid endDate format. Use ISO date (YYYY-MM-DD) or ISO datetime.");
        }
    }

    private LocalDateTime parseDateTimeOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private String syntheticEarningReference(Payment payment, Integer earningId) {
        String order = payment != null && payment.getOrderId() != null ? payment.getOrderId() : "ORDER";
        return "PAYOUT-" + order + "-E" + earningId;
    }

    private static BigDecimal scale2(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal parseBigDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    private static Integer parseInteger(Object value) {
        if (value instanceof Number n) {
            return n.intValue();
        }
        if (value == null) {
            return null;
        }
        try {
            return Integer.valueOf(value.toString());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static List<Integer> parseIntegerList(Object value) {
        List<Integer> result = new ArrayList<>();
        if (value instanceof Collection<?> col) {
            for (Object elem : col) {
                Integer parsed = parseInteger(elem);
                if (parsed != null) {
                    result.add(parsed);
                }
            }
        }
        return result;
    }

    private static String stringOrNull(Object value) {
        return value == null ? null : value.toString();
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }

    private static String safeLower(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private record DisputeOverlay(boolean active, String reason) {}
}
