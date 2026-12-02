package com.olp.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olp.dto.PayoutStatementCorrectionRequest;
import com.olp.dto.PayoutStatementGenerateRequest;
import com.olp.dto.PayoutStatementResponse;
import com.olp.dto.StatementCourseLineItemDto;
import com.olp.entity.Course;
import com.olp.entity.InstructorPayout;
import com.olp.entity.InstructorPayoutAccount;
import com.olp.entity.InstructorPayoutStatement;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseRepository;
import com.olp.repository.InstructorPayoutRepository;
import com.olp.repository.InstructorPayoutStatementRepository;
import com.olp.repository.PaymentRepository;
import com.olp.repository.UserRepository;
import com.olp.repository.WalletRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Step 64 / FR-I72 — Instructor Payout Statements & TDS Service.
 * - Generates period statements showing gross, commission, FR-A25 admin tax/TDS rates, and net payable.
 * - Downloadable as PDF from the immutable snapshot.
 * - Enforces DR-PY06 immutability: issued statements are never overwritten; corrections create version vN+1.
 */
@Service
public class InstructorPayoutStatementService {

    private static final Set<String> ALLOWED_PERIOD_TYPES = Set.of(
            "MONTHLY", "QUARTERLY", "FINANCIAL_YEAR", "CUSTOM"
    );
    private static final DateTimeFormatter COMPACT_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final InstructorPayoutStatementRepository statementRepository;
    private final CourseRepository courseRepository;
    private final PaymentRepository paymentRepository;
    private final InstructorPayoutRepository payoutRepository;
    private final UserRepository userRepository;
    private final WalletRepository lockRepository;
    private final PaymentPolicyService paymentPolicyService;
    private final FinancialGovernanceService governanceService;
    private final InstructorPayoutAccountService payoutAccountService;
    private final PaymentAuditService paymentAuditService;
    private final PayoutStatementPdfRenderer pdfRenderer;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    public InstructorPayoutStatementService(
            InstructorPayoutStatementRepository statementRepository,
            CourseRepository courseRepository,
            PaymentRepository paymentRepository,
            InstructorPayoutRepository payoutRepository,
            UserRepository userRepository,
            WalletRepository lockRepository,
            PaymentPolicyService paymentPolicyService,
            FinancialGovernanceService governanceService,
            InstructorPayoutAccountService payoutAccountService,
            PaymentAuditService paymentAuditService,
            PayoutStatementPdfRenderer pdfRenderer) {
        this.statementRepository = statementRepository;
        this.courseRepository = courseRepository;
        this.paymentRepository = paymentRepository;
        this.payoutRepository = payoutRepository;
        this.userRepository = userRepository;
        this.lockRepository = lockRepository;
        this.paymentPolicyService = paymentPolicyService;
        this.governanceService = governanceService;
        this.payoutAccountService = payoutAccountService;
        this.paymentAuditService = paymentAuditService;
        this.pdfRenderer = pdfRenderer;
    }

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
     * Generates version 1 of an immutable payout & TDS statement for the chosen period.
     * Refuses to overwrite an already-issued period statement (DR-PY06); use correctStatement instead.
     */
    @Transactional
    public PayoutStatementResponse generateStatement(User actor, PayoutStatementGenerateRequest request) {
        requireInstructorOrAdmin(actor);
        if (request == null) {
            throw new IllegalArgumentException("Statement generation parameters are required.");
        }

        User targetInstructor = resolveTargetInstructor(actor, request.getInstructorId());
        PeriodWindow window = resolvePeriodWindow(request);
        String seriesKey = buildSeriesKey(targetInstructor.getId(), window.start(), window.end());

        lockRepository.lockStudent(targetInstructor.getId());

        List<InstructorPayoutStatement> existingVersions =
                statementRepository.findBySeriesKeyOrderByVersionDesc(seriesKey);
        if (!existingVersions.isEmpty()) {
            InstructorPayoutStatement latest = existingVersions.get(0);
            throw new IllegalStateException(
                    "Immutable statement already exists for period " + window.label()
                            + " (current version: v" + latest.getVersionNumber()
                            + ", statement #" + latest.getStatementNumber()
                            + "). Issue a correction to create a new version (DR-PY06).");
        }

        InstructorPayoutStatement created = createImmutableStatementVersion(
                targetInstructor,
                actor,
                window,
                seriesKey,
                1,
                null,
                null,
                BigDecimal.ZERO
        );
        InstructorPayoutStatement saved = statementRepository.save(created);
        recordStatementAudit(saved, "payout.statement.issued");
        return toResponse(saved);
    }

    /**
     * DR-PY06: Creates a new immutable correction version (vN+1) superseding the current latest version
     * without altering any previously issued financial figures.
     */
    @Transactional
    public PayoutStatementResponse correctStatement(
            User actor,
            Integer statementId,
            PayoutStatementCorrectionRequest request) {

        requireInstructorOrAdmin(actor);
        if (request == null || request.getCorrectionReason() == null || request.getCorrectionReason().trim().length() < 5) {
            throw new IllegalArgumentException("correctionReason (at least 5 characters) is required for a statement correction (DR-PY06).");
        }

        InstructorPayoutStatement requested = statementRepository.findByIdWithUsers(statementId)
                .orElseThrow(() -> new ResourceNotFoundException("Payout statement not found: " + statementId));
        enforceStatementAccess(actor, requested);

        boolean isAdmin = "admin".equalsIgnoreCase(actor.getRole());
        BigDecimal adjustment = request.getAdjustmentAmount() == null
                ? BigDecimal.ZERO
                : scale2(request.getAdjustmentAmount());
        if (!isAdmin && adjustment.compareTo(BigDecimal.ZERO) != 0) {
            throw new AccessDeniedException("Only administrators may apply manual monetary adjustments during statement correction.");
        }

        User targetInstructor = requested.getInstructor();
        lockRepository.lockStudent(targetInstructor.getId());

        List<InstructorPayoutStatement> seriesVersions =
                statementRepository.findBySeriesKeyOrderByVersionDesc(requested.getStatementSeriesKey());
        if (seriesVersions.isEmpty()) {
            throw new ResourceNotFoundException("Payout statement series not found.");
        }

        InstructorPayoutStatement currentLatest = seriesVersions.get(0);
        // Mark previous latest as SUPERSEDED (only status & is_latest pointers change; all financial columns are updatable=false)
        currentLatest.setStatus("SUPERSEDED");
        currentLatest.setIsLatest(Boolean.FALSE);
        statementRepository.save(currentLatest);

        PeriodWindow window = new PeriodWindow(
                currentLatest.getPeriodType(),
                currentLatest.getPeriodLabel(),
                currentLatest.getPeriodStart(),
                currentLatest.getPeriodEnd()
        );
        int nextVersion = currentLatest.getVersionNumber() + 1;

        InstructorPayoutStatement corrected = createImmutableStatementVersion(
                targetInstructor,
                actor,
                window,
                currentLatest.getStatementSeriesKey(),
                nextVersion,
                currentLatest.getId(),
                request.getCorrectionReason().trim(),
                adjustment
        );
        InstructorPayoutStatement saved = statementRepository.save(corrected);
        recordStatementAudit(saved, "payout.statement.corrected");
        return toResponse(saved);
    }

    /**
     * Lists statements for the authenticated instructor (or admin-scoped), with pagination and latestOnly toggle.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> listStatements(
            User actor,
            Integer requestedInstructorId,
            boolean latestOnly,
            String periodType,
            int page,
            int size) {

        requireInstructorOrAdmin(actor);
        if (page < 0 || page > 1000000 || size < 1 || size > 200) {
            throw new IllegalArgumentException("Choose page >= 0 and size between 1 and 200.");
        }

        boolean isAdmin = "admin".equalsIgnoreCase(actor.getRole());
        Integer scopedInstructorId = isAdmin ? requestedInstructorId : actor.getId();
        if (!isAdmin && requestedInstructorId != null && !Objects.equals(requestedInstructorId, actor.getId())) {
            throw new AccessDeniedException("Instructors may only view their own payout statements.");
        }

        String normalizedPeriodType = (periodType == null || periodType.isBlank() || "ALL".equalsIgnoreCase(periodType))
                ? "ALL"
                : periodType.trim().toUpperCase(Locale.ROOT);
        if (!"ALL".equals(normalizedPeriodType) && !ALLOWED_PERIOD_TYPES.contains(normalizedPeriodType)) {
            throw new IllegalArgumentException("Invalid periodType. Allowed: ALL, MONTHLY, QUARTERLY, FINANCIAL_YEAR, CUSTOM.");
        }

        List<InstructorPayoutStatement> raw = scopedInstructorId == null
                ? statementRepository.findAllOrderByPeriodDesc()
                : statementRepository.findByInstructorIdOrderByPeriodDesc(scopedInstructorId);

        List<PayoutStatementResponse> filtered = raw.stream()
                .filter(s -> !latestOnly || Boolean.TRUE.equals(s.getIsLatest()))
                .filter(s -> "ALL".equals(normalizedPeriodType) || normalizedPeriodType.equalsIgnoreCase(s.getPeriodType()))
                .map(this::toResponse)
                .toList();

        long totalElements = filtered.size();
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        int from = Math.min(page * size, filtered.size());
        int to = Math.min(from + size, filtered.size());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("statements", filtered.subList(from, to));
        result.put("page", page);
        result.put("size", size);
        result.put("totalElements", totalElements);
        result.put("totalPages", totalPages);
        result.put("latestOnly", latestOnly);
        result.put("periodType", normalizedPeriodType);
        result.put("currentAdminTaxRates", getCurrentAdminTaxRates());
        return result;
    }

    /**
     * Fetches a single immutable statement by ID.
     */
    @Transactional(readOnly = true)
    public PayoutStatementResponse getStatement(User actor, Integer statementId) {
        requireInstructorOrAdmin(actor);
        InstructorPayoutStatement statement = statementRepository.findByIdWithUsers(statementId)
                .orElseThrow(() -> new ResourceNotFoundException("Payout statement not found: " + statementId));
        enforceStatementAccess(actor, statement);
        return toResponse(statement);
    }

    /**
     * Lists all immutable versions (v1, v2, ...) in a statement's period series (DR-PY06).
     */
    @Transactional(readOnly = true)
    public List<PayoutStatementResponse> getStatementVersions(User actor, Integer statementId) {
        requireInstructorOrAdmin(actor);
        InstructorPayoutStatement statement = statementRepository.findByIdWithUsers(statementId)
                .orElseThrow(() -> new ResourceNotFoundException("Payout statement not found: " + statementId));
        enforceStatementAccess(actor, statement);
        return statementRepository.findBySeriesKeyOrderByVersionDesc(statement.getStatementSeriesKey())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Renders and returns the downloadable PDF bytes for an immutable statement version.
     */
    @Transactional(readOnly = true)
    public StatementPdfDownload renderStatementPdf(User actor, Integer statementId) {
        PayoutStatementResponse statement = getStatement(actor, statementId);
        byte[] pdfBytes = pdfRenderer.renderPdf(statement);
        String filename = "payout-statement-" + statement.getStatementNumber() + ".pdf";
        return new StatementPdfDownload(filename, pdfBytes, statement.getSha256Digest());
    }

    /**
     * Returns currently active FR-A25 admin-configured tax & commission rates for UI preview.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getCurrentAdminTaxRates() {
        Map<String, Object> policy = paymentPolicyService.current();
        BigDecimal commissionRate = parseRate(policy.get("commissionRate"), new BigDecimal("0.20"));
        BigDecimal commissionGstRate = governanceService.commissionTaxRate();
        BigDecimal tdsRate = governanceService.withholdingRate();
        Map<String, Object> rates = new LinkedHashMap<>();
        rates.put("commissionRate", commissionRate);
        rates.put("commissionGstRate", commissionGstRate);
        rates.put("tdsRate", tdsRate);
        return rates;
    }

    // =========================================================================
    // Core Statement Calculation (FR-A25 Rates & DR-PY06 Snapshot)
    // =========================================================================

    private InstructorPayoutStatement createImmutableStatementVersion(
            User instructor,
            User issuedBy,
            PeriodWindow window,
            String seriesKey,
            int versionNumber,
            Integer supersedesId,
            String correctionReason,
            BigDecimal adjustmentAmount) {

        // Read admin-configured FR-A25 rates at issuance time
        Map<String, Object> policy = paymentPolicyService.current();
        BigDecimal defaultCommissionRate = parseRate(policy.get("commissionRate"), new BigDecimal("0.20"));
        BigDecimal commissionGstRate = governanceService.commissionTaxRate();
        BigDecimal tdsRate = governanceService.withholdingRate();

        List<Course> instructorCourses = courseRepository.findByInstructorId(instructor.getId());
        List<Integer> courseIds = instructorCourses.stream().map(Course::getId).toList();

        List<Payment> confirmedPayments = courseIds.isEmpty()
                ? List.of()
                : paymentRepository.findConfirmedPaymentsForEarnings(courseIds, window.start(), window.end());

        BigDecimal totalGrossSales = BigDecimal.ZERO;
        BigDecimal totalRefunds = BigDecimal.ZERO;
        BigDecimal totalCommission = BigDecimal.ZERO;
        BigDecimal totalBaseCommission = BigDecimal.ZERO;
        BigDecimal totalCommissionGst = BigDecimal.ZERO;
        BigDecimal totalGrossRoyalty = BigDecimal.ZERO;
        BigDecimal totalTds = BigDecimal.ZERO;

        Map<Integer, CourseAccumulator> courseAccMap = new LinkedHashMap<>();

        for (Payment p : confirmedPayments) {
            BigDecimal cash = nonNull(p.getAmount());
            BigDecimal wallet = nonNull(p.getWalletAmountUsed());
            BigDecimal sale = scale2(cash.add(wallet));

            BigDecimal refund = BigDecimal.ZERO;
            if ("refunded".equalsIgnoreCase(p.getRefundStatus())) {
                refund = scale2(p.getRefundAmount() != null ? p.getRefundAmount() : sale);
                if (refund.compareTo(sale) > 0) {
                    refund = sale;
                }
            }
            BigDecimal netSale = scale2(sale.subtract(refund).max(BigDecimal.ZERO));

            BigDecimal recordedFee = p.getPlatformFee() != null
                    ? scale2(p.getPlatformFee())
                    : scale2(sale.multiply(defaultCommissionRate));
            BigDecimal netFee;
            if (sale.signum() <= 0 || netSale.signum() <= 0) {
                netFee = BigDecimal.ZERO;
            } else if (refund.signum() > 0) {
                netFee = recordedFee.multiply(netSale).divide(sale, 2, RoundingMode.HALF_UP);
            } else {
                netFee = recordedFee;
            }

            BigDecimal baseComm = commissionGstRate.signum() > 0
                    ? netFee.divide(BigDecimal.ONE.add(commissionGstRate), 2, RoundingMode.HALF_UP)
                    : netFee;
            BigDecimal commGst = scale2(netFee.subtract(baseComm));
            BigDecimal grossRoyalty = scale2(netSale.subtract(netFee).max(BigDecimal.ZERO));
            BigDecimal rowTds = scale2(grossRoyalty.multiply(tdsRate));
            BigDecimal rowNetPayable = scale2(grossRoyalty.subtract(rowTds));

            totalGrossSales = totalGrossSales.add(sale);
            totalRefunds = totalRefunds.add(refund);
            totalCommission = totalCommission.add(netFee);
            totalBaseCommission = totalBaseCommission.add(baseComm);
            totalCommissionGst = totalCommissionGst.add(commGst);
            totalGrossRoyalty = totalGrossRoyalty.add(grossRoyalty);
            totalTds = totalTds.add(rowTds);

            Integer cid = p.getCourse() != null ? p.getCourse().getId() : 0;
            String cTitle = p.getCourse() != null ? p.getCourse().getTitle() : "Course";
            CourseAccumulator acc = courseAccMap.computeIfAbsent(cid, id -> new CourseAccumulator(id, cTitle));
            acc.transactionCount++;
            acc.grossSales = acc.grossSales.add(sale);
            acc.refunds = acc.refunds.add(refund);
            acc.netSales = acc.netSales.add(netSale);
            acc.totalCommission = acc.totalCommission.add(netFee);
            acc.grossRoyalty = acc.grossRoyalty.add(grossRoyalty);
            acc.tdsAmount = acc.tdsAmount.add(rowTds);
            acc.netPayable = acc.netPayable.add(rowNetPayable);
        }

        BigDecimal netSales = scale2(totalGrossSales.subtract(totalRefunds).max(BigDecimal.ZERO));
        BigDecimal grossRoyaltyTotal = scale2(totalGrossRoyalty);
        // Reconcile statement-level TDS cleanly with admin FR-A25 rate
        BigDecimal statementTds = scale2(grossRoyaltyTotal.multiply(tdsRate));
        BigDecimal cleanAdjustment = scale2(adjustmentAmount);
        BigDecimal netPayable = scale2(grossRoyaltyTotal.subtract(statementTds).add(cleanAdjustment));

        // Summarize settled payouts within the statement period
        List<InstructorPayout> instructorPayouts =
                payoutRepository.findByInstructorIdOrderByPayoutDateDesc(instructor.getId());
        int payoutsCount = 0;
        BigDecimal paidOutInPeriod = BigDecimal.ZERO;
        for (InstructorPayout payout : instructorPayouts) {
            LocalDateTime pDate = payout.getPayoutDate();
            if (pDate != null && !pDate.isBefore(window.start()) && !pDate.isAfter(window.end())
                    && "successful".equalsIgnoreCase(payout.getEffectiveStatus())) {
                payoutsCount++;
                paidOutInPeriod = paidOutInPeriod.add(nonNull(payout.getAmount()));
            }
        }

        // Snapshot masked PAN & payout destination from FR-I50 account
        Optional<InstructorPayoutAccount> accountOpt = payoutAccountService.findByInstructorId(instructor.getId());
        String maskedPan = accountOpt.map(InstructorPayoutAccount::getMaskedPan).orElse(null);
        String maskedDestination = accountOpt
                .map(a -> a.getAccountType() + " " + a.getMaskedAccount())
                .orElse(null);

        List<StatementCourseLineItemDto> lineItems = courseAccMap.values().stream()
                .map(CourseAccumulator::toDto)
                .sorted(Comparator.comparing(StatementCourseLineItemDto::getNetPayable).reversed())
                .toList();

        String lineItemsJson = serializeLineItems(lineItems);
        String statementNumber = buildStatementNumber(instructor.getId(), window, versionNumber);
        LocalDateTime issuedAt = LocalDateTime.now();

        String digestInput = String.join("|",
                statementNumber,
                seriesKey,
                String.valueOf(versionNumber),
                String.valueOf(instructor.getId()),
                window.start().toString(),
                window.end().toString(),
                scale2(totalGrossSales).toPlainString(),
                scale2(totalRefunds).toPlainString(),
                scale2(totalCommission).toPlainString(),
                tdsRate.toPlainString(),
                statementTds.toPlainString(),
                cleanAdjustment.toPlainString(),
                netPayable.toPlainString(),
                lineItemsJson
        );
        String sha256 = sha256Hex(digestInput);

        InstructorPayoutStatement entity = new InstructorPayoutStatement();
        entity.setStatementNumber(statementNumber);
        entity.setStatementSeriesKey(seriesKey);
        entity.setVersionNumber(versionNumber);
        entity.setInstructor(instructor);
        entity.setPeriodType(window.periodType());
        entity.setPeriodLabel(window.label());
        entity.setPeriodStart(window.start());
        entity.setPeriodEnd(window.end());
        entity.setCurrency("INR");
        entity.setGrossSales(scale2(totalGrossSales));
        entity.setRefundsAmount(scale2(totalRefunds));
        entity.setNetSales(netSales);
        entity.setCommissionRate(scale4(defaultCommissionRate));
        entity.setBaseCommission(scale2(totalBaseCommission));
        entity.setCommissionGstRate(scale4(commissionGstRate));
        entity.setCommissionGstAmount(scale2(totalCommissionGst));
        entity.setTotalCommission(scale2(totalCommission));
        entity.setGrossRoyalty(grossRoyaltyTotal);
        entity.setTdsRate(scale4(tdsRate));
        entity.setTdsAmount(statementTds);
        entity.setAdjustmentAmount(cleanAdjustment);
        entity.setNetPayableAmount(netPayable);
        entity.setConfirmedTransactionsCount(confirmedPayments.size());
        entity.setPayoutsCount(payoutsCount);
        entity.setPaidOutInPeriod(scale2(paidOutInPeriod));
        entity.setMaskedPan(maskedPan);
        entity.setMaskedPayoutAccount(maskedDestination);
        entity.setLineItemsJson(lineItemsJson);
        entity.setStatus("ISSUED");
        entity.setIsLatest(Boolean.TRUE);
        entity.setSupersedesStatementId(supersedesId);
        entity.setCorrectionReason(correctionReason);
        entity.setSha256Digest(sha256);
        entity.setIssuedBy(issuedBy);
        entity.setIssuedAt(issuedAt);
        return entity;
    }

    // =========================================================================
    // Mapping, Validation & Helpers
    // =========================================================================

    private PayoutStatementResponse toResponse(InstructorPayoutStatement entity) {
        PayoutStatementResponse dto = new PayoutStatementResponse();
        dto.setId(entity.getId());
        dto.setStatementNumber(entity.getStatementNumber());
        dto.setStatementSeriesKey(entity.getStatementSeriesKey());
        dto.setVersionNumber(entity.getVersionNumber());
        dto.setStatus(entity.getStatus());
        dto.setLatest(Boolean.TRUE.equals(entity.getIsLatest()));
        dto.setImmutable(true);
        dto.setSupersedesStatementId(entity.getSupersedesStatementId());
        dto.setCorrectionReason(entity.getCorrectionReason());
        if (entity.getInstructor() != null) {
            dto.setInstructorId(entity.getInstructor().getId());
            dto.setInstructorName(entity.getInstructor().getName());
            dto.setInstructorEmail(entity.getInstructor().getEmail());
        }
        dto.setPeriodType(entity.getPeriodType());
        dto.setPeriodLabel(entity.getPeriodLabel());
        dto.setPeriodStart(entity.getPeriodStart());
        dto.setPeriodEnd(entity.getPeriodEnd());
        dto.setCurrency(entity.getCurrency());
        dto.setGrossSales(entity.getGrossSales());
        dto.setRefundsAmount(entity.getRefundsAmount());
        dto.setNetSales(entity.getNetSales());
        dto.setCommissionRate(entity.getCommissionRate());
        dto.setBaseCommission(entity.getBaseCommission());
        dto.setCommissionGstRate(entity.getCommissionGstRate());
        dto.setCommissionGstAmount(entity.getCommissionGstAmount());
        dto.setTotalCommission(entity.getTotalCommission());
        dto.setGrossRoyalty(entity.getGrossRoyalty());
        dto.setTdsRate(entity.getTdsRate());
        dto.setTdsAmount(entity.getTdsAmount());
        dto.setAdjustmentAmount(entity.getAdjustmentAmount());
        dto.setNetPayableAmount(entity.getNetPayableAmount());
        dto.setConfirmedTransactionsCount(entity.getConfirmedTransactionsCount());
        dto.setPayoutsCount(entity.getPayoutsCount());
        dto.setPaidOutInPeriod(entity.getPaidOutInPeriod());
        dto.setMaskedPan(entity.getMaskedPan());
        dto.setMaskedPayoutAccount(entity.getMaskedPayoutAccount());
        dto.setSha256Digest(entity.getSha256Digest());
        if (entity.getIssuedBy() != null) {
            dto.setIssuedByName(entity.getIssuedBy().getName());
        }
        dto.setIssuedAt(entity.getIssuedAt());
        dto.setPdfDownloadUrl("/api/instructor/payout-statements/" + entity.getId() + "/pdf");
        dto.setCourseLineItems(deserializeLineItems(entity.getLineItemsJson()));
        return dto;
    }

    private void recordStatementAudit(InstructorPayoutStatement saved, String eventType) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("statementId", saved.getId());
        data.put("statementNumber", saved.getStatementNumber());
        data.put("seriesKey", saved.getStatementSeriesKey());
        data.put("versionNumber", saved.getVersionNumber());
        data.put("instructorId", saved.getInstructor().getId());
        data.put("periodLabel", saved.getPeriodLabel());
        data.put("grossSales", saved.getGrossSales());
        data.put("totalCommission", saved.getTotalCommission());
        data.put("tdsRate", saved.getTdsRate());
        data.put("tdsAmount", saved.getTdsAmount());
        data.put("netPayableAmount", saved.getNetPayableAmount());
        data.put("supersedesStatementId", saved.getSupersedesStatementId());
        data.put("sha256Digest", saved.getSha256Digest());
        paymentAuditService.record("stmt-" + UUID.randomUUID(), eventType, data);
    }

    private PeriodWindow resolvePeriodWindow(PayoutStatementGenerateRequest request) {
        if (request.getMonth() != null && !request.getMonth().isBlank()) {
            try {
                YearMonth ym = YearMonth.parse(request.getMonth().trim());
                LocalDateTime start = ym.atDay(1).atStartOfDay();
                LocalDateTime end = ym.atEndOfMonth().atTime(LocalTime.of(23, 59, 59));
                return new PeriodWindow("MONTHLY", ym.toString(), start, end);
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("Invalid month format. Use YYYY-MM (e.g., 2026-11).");
            }
        }

        if (request.getStartDate() == null || request.getStartDate().isBlank()
                || request.getEndDate() == null || request.getEndDate().isBlank()) {
            throw new IllegalArgumentException("Provide either 'month' (YYYY-MM) or both 'startDate' and 'endDate'.");
        }

        LocalDateTime start = parseStart(request.getStartDate());
        LocalDateTime end = parseEnd(request.getEndDate());
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("endDate cannot be earlier than startDate.");
        }

        String periodType = (request.getPeriodType() == null || request.getPeriodType().isBlank())
                ? "CUSTOM"
                : request.getPeriodType().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_PERIOD_TYPES.contains(periodType)) {
            throw new IllegalArgumentException("Invalid periodType. Allowed: MONTHLY, QUARTERLY, FINANCIAL_YEAR, CUSTOM.");
        }

        String label = start.toLocalDate() + " to " + end.toLocalDate();
        return new PeriodWindow(periodType, label, start, end);
    }

    private LocalDateTime parseStart(String raw) {
        try {
            String trimmed = raw.trim();
            return trimmed.contains("T") ? LocalDateTime.parse(trimmed) : LocalDate.parse(trimmed).atStartOfDay();
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Invalid startDate format. Use YYYY-MM-DD or ISO datetime.");
        }
    }

    private LocalDateTime parseEnd(String raw) {
        try {
            String trimmed = raw.trim();
            return trimmed.contains("T")
                    ? LocalDateTime.parse(trimmed)
                    : LocalDate.parse(trimmed).atTime(LocalTime.of(23, 59, 59));
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Invalid endDate format. Use YYYY-MM-DD or ISO datetime.");
        }
    }

    private String buildSeriesKey(Integer instructorId, LocalDateTime start, LocalDateTime end) {
        return "I" + instructorId + "-" + start.format(COMPACT_DATE) + "_" + end.format(COMPACT_DATE);
    }

    private String buildStatementNumber(Integer instructorId, PeriodWindow window, int versionNumber) {
        String datePart = "MONTHLY".equals(window.periodType()) && window.label().matches("\\d{4}-\\d{2}")
                ? window.label()
                : window.start().format(COMPACT_DATE) + "-" + window.end().format(COMPACT_DATE);
        return "STMT-" + datePart + "-I" + instructorId + "-V" + versionNumber;
    }

    private User resolveTargetInstructor(User actor, Integer requestedInstructorId) {
        boolean isAdmin = "admin".equalsIgnoreCase(actor.getRole());
        if (!isAdmin) {
            if (requestedInstructorId != null && !Objects.equals(requestedInstructorId, actor.getId())) {
                throw new AccessDeniedException("Instructors may only generate payout statements for themselves.");
            }
            return actor;
        }
        if (requestedInstructorId == null) {
            return actor;
        }
        return userRepository.findById(requestedInstructorId)
                .orElseThrow(() -> new ResourceNotFoundException("Instructor not found: " + requestedInstructorId));
    }

    private void enforceStatementAccess(User actor, InstructorPayoutStatement statement) {
        boolean isAdmin = "admin".equalsIgnoreCase(actor.getRole());
        if (!isAdmin && (statement.getInstructor() == null || !Objects.equals(statement.getInstructor().getId(), actor.getId()))) {
            throw new AccessDeniedException("You do not have access to this payout statement.");
        }
    }

    private void requireInstructorOrAdmin(User user) {
        if (user == null || (!"instructor".equalsIgnoreCase(user.getRole()) && !"admin".equalsIgnoreCase(user.getRole()))) {
            throw new AccessDeniedException("Instructor or Administrator role required.");
        }
    }

    private String serializeLineItems(List<StatementCourseLineItemDto> items) {
        try {
            return objectMapper.writeValueAsString(items);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize statement line items.", ex);
        }
    }

    private List<StatementCourseLineItemDto> deserializeLineItems(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<StatementCourseLineItemDto>>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static BigDecimal nonNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal scale2(BigDecimal value) {
        return nonNull(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale4(BigDecimal value) {
        return nonNull(value).setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal parseRate(Object value, BigDecimal fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable.", ex);
        }
    }

    public record StatementPdfDownload(String filename, byte[] pdfBytes, String sha256Digest) {}

    private record PeriodWindow(String periodType, String label, LocalDateTime start, LocalDateTime end) {}

    private static class CourseAccumulator {
        final Integer courseId;
        final String courseTitle;
        int transactionCount = 0;
        BigDecimal grossSales = BigDecimal.ZERO;
        BigDecimal refunds = BigDecimal.ZERO;
        BigDecimal netSales = BigDecimal.ZERO;
        BigDecimal totalCommission = BigDecimal.ZERO;
        BigDecimal grossRoyalty = BigDecimal.ZERO;
        BigDecimal tdsAmount = BigDecimal.ZERO;
        BigDecimal netPayable = BigDecimal.ZERO;

        CourseAccumulator(Integer courseId, String courseTitle) {
            this.courseId = courseId;
            this.courseTitle = courseTitle;
        }

        StatementCourseLineItemDto toDto() {
            return new StatementCourseLineItemDto(
                    courseId,
                    courseTitle,
                    transactionCount,
                    scale2(grossSales),
                    scale2(refunds),
                    scale2(netSales),
                    scale2(totalCommission),
                    scale2(grossRoyalty),
                    scale2(tdsAmount),
                    scale2(netPayable)
            );
        }
    }
}
