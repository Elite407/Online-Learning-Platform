package com.olp.service;

import com.olp.dto.CourseEarningsBreakdownDto;
import com.olp.dto.EarningsPeriodPointDto;
import com.olp.dto.EarningsSummaryResponse;
import com.olp.dto.EarningsTransactionItemDto;
import com.olp.entity.Course;
import com.olp.entity.CourseInstructor;
import com.olp.entity.InstructorEarning;
import com.olp.entity.Payment;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.InstructorEarningRepository;
import com.olp.repository.PaymentRepository;
import com.olp.repository.UserRepository;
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
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Step 61 / FR-I48 — Instructor Earnings Summary Service.
 *
 * Calculates reconciled instructor earnings directly from the confirmed payment ledger (FR-PG04):
 *   netEarnings = sales - refunds - commission - taxes
 * Supports course-level and period-level filters, time-series grouping (DAY/WEEK/MONTH),
 * and strict instructor isolation (DR-05, US-I53).
 */
@Service
public class InstructorEarningsSummaryService {

    private static final BigDecimal DEFAULT_COMMISSION_RATE = new BigDecimal("0.20");
    private static final BigDecimal DEFAULT_TAX_RATE = new BigDecimal("0.18");
    private static final BigDecimal DEFAULT_COMMISSION_TAX_RATE = new BigDecimal("0.18");
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final PaymentRepository paymentRepository;
    private final InstructorEarningRepository instructorEarningRepository;
    private final CourseRepository courseRepository;
    private final CourseInstructorRepository courseInstructorRepository;
    private final PaymentPolicyService paymentPolicyService;
    private final FinancialGovernanceService financialGovernanceService;
    private final RoyaltyRefundService royaltyRefundService;
    private final UserRepository userRepository;

    public InstructorEarningsSummaryService(
            PaymentRepository paymentRepository,
            InstructorEarningRepository instructorEarningRepository,
            CourseRepository courseRepository,
            CourseInstructorRepository courseInstructorRepository,
            PaymentPolicyService paymentPolicyService,
            FinancialGovernanceService financialGovernanceService,
            RoyaltyRefundService royaltyRefundService,
            UserRepository userRepository) {
        this.paymentRepository = paymentRepository;
        this.instructorEarningRepository = instructorEarningRepository;
        this.courseRepository = courseRepository;
        this.courseInstructorRepository = courseInstructorRepository;
        this.paymentPolicyService = paymentPolicyService;
        this.financialGovernanceService = financialGovernanceService;
        this.royaltyRefundService = royaltyRefundService;
        this.userRepository = userRepository;
    }

    public User resolveUser(Authentication authentication) {
        if (authentication == null || authentication.getPrincipal() == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof User user) {
            return user;
        }
        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new InvalidCredentialsException("User not found"));
    }

    /**
     * FR-I48: Builds the reconciled instructor earnings summary dashboard with per-course and per-period breakdowns.
     * Counts strictly confirmed ('success') payments (FR-PG04).
     */
    @Transactional(readOnly = true)
    public EarningsSummaryResponse getEarningsSummary(
            User currentUser,
            Integer courseId,
            String period,
            String startDateStr,
            String endDateStr,
            String groupBy) {

        validateRole(currentUser);
        Set<Integer> allowedCourseIds = resolveAuthorizedCourseIds(currentUser, courseId);

        String normalizedPeriod = normalizePeriod(period, startDateStr, endDateStr);
        DateWindow window = resolveDateWindow(normalizedPeriod, startDateStr, endDateStr);
        String bucketMode = normalizeGroupBy(groupBy, normalizedPeriod);

        EarningsSummaryResponse response = new EarningsSummaryResponse();
        response.setInstructorId(currentUser.getId());
        response.setInstructorName(currentUser.getName());
        response.setCourseIdFilter(courseId);
        response.setPeriod(normalizedPeriod);
        response.setGroupBy(bucketMode);
        response.setStartDate(window.start() != null ? window.start().toLocalDate().toString() : null);
        response.setEndDate(window.end() != null ? window.end().toLocalDate().toString() : null);
        response.setCurrency("INR");

        if (allowedCourseIds.isEmpty()) {
            return response;
        }

        // Fetch strictly confirmed FR-PG04 payments from transaction ledger
        List<Payment> confirmedPayments = paymentRepository.findConfirmedPaymentsForEarnings(
                allowedCourseIds, window.start(), window.end());

        // Map payout statuses from InstructorEarning ledger by paymentId
        Map<Integer, InstructorEarning> earningByPaymentId = loadEarningMap(currentUser, courseId);
        BigDecimal withholdingRate = financialGovernanceService != null
                ? financialGovernanceService.withholdingRate()
                : BigDecimal.ZERO;

        BigDecimal totalSales = ZERO;
        BigDecimal totalRefunds = ZERO;
        BigDecimal pendingRefunds = ZERO;
        BigDecimal totalCommission = ZERO;
        BigDecimal totalCommissionTax = ZERO;
        BigDecimal totalWithholdingTax = ZERO;
        BigDecimal totalTaxes = ZERO;
        BigDecimal netEarnings = ZERO;
        BigDecimal inclusiveSalesGst = ZERO;

        BigDecimal paidOutAmount = ZERO;
        BigDecimal unpaidBalanceAmount = ZERO;
        BigDecimal haltedAmount = ZERO;

        long confirmedCount = 0L;
        long refundedCount = 0L;

        Map<Integer, CourseAccumulator> courseAccMap = new LinkedHashMap<>();
        Map<String, PeriodAccumulator> periodAccMap = new TreeMap<>();

        for (Payment payment : confirmedPayments) {
            TransactionAccounting calc = computeTransactionAccounting(payment, withholdingRate);
            confirmedCount++;

            if (calc.refunded) {
                refundedCount++;
            }

            totalSales = totalSales.add(calc.sales);
            totalRefunds = totalRefunds.add(calc.refunds);
            pendingRefunds = pendingRefunds.add(calc.pendingRefunds);
            totalCommission = totalCommission.add(calc.baseCommission);
            totalCommissionTax = totalCommissionTax.add(calc.commissionTax);
            totalWithholdingTax = totalWithholdingTax.add(calc.withholdingTax);
            totalTaxes = totalTaxes.add(calc.totalTaxes);
            netEarnings = netEarnings.add(calc.netEarnings);
            inclusiveSalesGst = inclusiveSalesGst.add(calc.inclusiveSalesGst);

            // Track payout settlement state for this confirmed sale
            InstructorEarning ie = earningByPaymentId.get(payment.getId());
            String payoutStatus = ie != null && ie.getPayoutStatus() != null
                    ? ie.getPayoutStatus().toLowerCase(Locale.ROOT)
                    : (calc.netEarnings.signum() > 0 ? "unpaid" : "refunded");

            if ("paid".equals(payoutStatus)) {
                paidOutAmount = paidOutAmount.add(calc.netEarnings);
            } else if ("halted".equals(payoutStatus)) {
                haltedAmount = haltedAmount.add(calc.netEarnings);
            } else if ("unpaid".equals(payoutStatus) || "processing".equals(payoutStatus)
                    || "failed".equals(payoutStatus) || "delayed".equals(payoutStatus)) {
                if (!"pending".equalsIgnoreCase(payment.getRefundStatus())) {
                    unpaidBalanceAmount = unpaidBalanceAmount.add(calc.netEarnings);
                }
            }

            // Per-course aggregation
            Course c = payment.getCourse();
            CourseAccumulator cAcc = courseAccMap.computeIfAbsent(
                    c.getId(), id -> new CourseAccumulator(c.getId(), c.getTitle()));
            cAcc.record(calc);

            // Per-period time-series aggregation
            String bucket = formatBucket(payment.getCreatedAt(), bucketMode);
            periodAccMap.computeIfAbsent(bucket, PeriodAccumulator::new).record(calc);
        }

        final BigDecimal grandNet = netEarnings;
        List<CourseEarningsBreakdownDto> courseBreakdowns = courseAccMap.values().stream()
                .map(acc -> acc.toDto(grandNet))
                .sorted(Comparator
                        .comparing(CourseEarningsBreakdownDto::getNetEarnings).reversed()
                        .thenComparing(CourseEarningsBreakdownDto::getSales, Comparator.reverseOrder())
                        .thenComparingInt(CourseEarningsBreakdownDto::getCourseId))
                .collect(Collectors.toList());

        List<EarningsPeriodPointDto> periodSeries = periodAccMap.values().stream()
                .map(PeriodAccumulator::toDto)
                .collect(Collectors.toList());

        BigDecimal refundDebt = (!"admin".equalsIgnoreCase(currentUser.getRole()) && royaltyRefundService != null)
                ? royaltyRefundService.debt(currentUser.getId())
                : ZERO;

        response.setTotalSales(scale2(totalSales));
        response.setTotalRefunds(scale2(totalRefunds));
        response.setPendingRefunds(scale2(pendingRefunds));
        response.setTotalCommission(scale2(totalCommission));
        response.setTotalCommissionTax(scale2(totalCommissionTax));
        response.setTotalWithholdingTax(scale2(totalWithholdingTax));
        response.setTotalTaxes(scale2(totalTaxes));
        response.setNetEarnings(scale2(netEarnings));
        response.setInclusiveSalesGst(scale2(inclusiveSalesGst));
        response.setPaidOutAmount(scale2(paidOutAmount));
        response.setUnpaidBalanceAmount(scale2(unpaidBalanceAmount));
        response.setHaltedAmount(scale2(haltedAmount));
        response.setOutstandingRefundDebt(scale2(refundDebt));
        response.setConfirmedTransactionsCount(confirmedCount);
        response.setRefundedTransactionsCount(refundedCount);
        response.setCoursesWithSalesCount(courseBreakdowns.size());
        response.setCourseBreakdowns(courseBreakdowns);
        response.setPeriodSeries(periodSeries);
        return response;
    }

    /**
     * FR-I48: Paginated confirmed transaction ledger backing the instructor's earnings summary.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getEarningsTransactions(
            User currentUser,
            Integer courseId,
            String period,
            String startDateStr,
            String endDateStr,
            int page,
            int size) {

        validateRole(currentUser);
        if (page < 0 || size < 1 || size > 200) {
            throw new IllegalArgumentException("page must be >= 0 and size must be between 1 and 200");
        }

        Set<Integer> allowedCourseIds = resolveAuthorizedCourseIds(currentUser, courseId);
        String normalizedPeriod = normalizePeriod(period, startDateStr, endDateStr);
        DateWindow window = resolveDateWindow(normalizedPeriod, startDateStr, endDateStr);

        if (allowedCourseIds.isEmpty()) {
            return Map.of(
                    "transactions", Collections.emptyList(),
                    "page", page,
                    "size", size,
                    "totalElements", 0,
                    "totalPages", 0);
        }

        List<Payment> allConfirmed = paymentRepository.findConfirmedPaymentsForEarnings(
                allowedCourseIds, window.start(), window.end());

        int totalElements = allConfirmed.size();
        int totalPages = (int) Math.ceil((double) totalElements / size);
        int fromIdx = Math.min(page * size, totalElements);
        int toIdx = Math.min(fromIdx + size, totalElements);
        List<Payment> slice = allConfirmed.subList(fromIdx, toIdx);

        Map<Integer, InstructorEarning> earningByPaymentId = loadEarningMap(currentUser, courseId);
        BigDecimal withholdingRate = financialGovernanceService != null
                ? financialGovernanceService.withholdingRate()
                : BigDecimal.ZERO;

        List<EarningsTransactionItemDto> items = new ArrayList<>(slice.size());
        for (Payment p : slice) {
            TransactionAccounting calc = computeTransactionAccounting(p, withholdingRate);
            InstructorEarning ie = earningByPaymentId.get(p.getId());

            EarningsTransactionItemDto dto = new EarningsTransactionItemDto();
            dto.setPaymentId(p.getId());
            dto.setOrderId(p.getOrderId());
            dto.setInvoiceNumber(p.getInvoiceNumber());
            dto.setCourseId(p.getCourse().getId());
            dto.setCourseTitle(p.getCourse().getTitle());
            dto.setStudentId(p.getStudent() != null ? p.getStudent().getId() : null);
            dto.setStudentName(p.getStudent() != null ? p.getStudent().getName() : null);
            dto.setPaymentMethod(p.getPaymentMethod());
            dto.setCurrency(p.getCurrency());
            dto.setSales(calc.sales);
            dto.setRefunds(calc.refunds);
            dto.setCommission(calc.baseCommission);
            dto.setCommissionTax(calc.commissionTax);
            dto.setWithholdingTax(calc.withholdingTax);
            dto.setTaxes(calc.totalTaxes);
            dto.setNetEarnings(calc.netEarnings);
            dto.setRefundStatus(p.getRefundStatus() != null ? p.getRefundStatus() : "none");
            dto.setPayoutStatus(ie != null ? ie.getPayoutStatus() : (calc.netEarnings.signum() > 0 ? "unpaid" : "refunded"));
            dto.setTransactionDate(p.getCreatedAt());
            items.add(dto);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("transactions", items);
        result.put("page", page);
        result.put("size", size);
        result.put("totalElements", totalElements);
        result.put("totalPages", totalPages);
        result.put("period", normalizedPeriod);
        return result;
    }

    // =========================================================================
    // Accounting & Authorization Helpers
    // =========================================================================

    private TransactionAccounting computeTransactionAccounting(Payment p, BigDecimal withholdingRate) {
        BigDecimal cash = p.getAmount() != null ? p.getAmount() : BigDecimal.ZERO;
        BigDecimal wallet = p.getWalletAmountUsed() != null ? p.getWalletAmountUsed() : BigDecimal.ZERO;
        BigDecimal sales = scale2(cash.add(wallet));

        String refundStatus = p.getRefundStatus() != null ? p.getRefundStatus().toLowerCase(Locale.ROOT) : "none";
        BigDecimal rawRefund = p.getRefundAmount() != null ? p.getRefundAmount() : BigDecimal.ZERO;

        BigDecimal confirmedRefund = ZERO;
        BigDecimal pendingRefund = ZERO;
        boolean refunded = false;

        if ("refunded".equals(refundStatus)) {
            confirmedRefund = scale2(rawRefund.signum() > 0 ? rawRefund.min(sales) : sales);
            refunded = true;
        } else if ("pending".equals(refundStatus)) {
            pendingRefund = scale2(rawRefund.signum() > 0 ? rawRefund.min(sales) : sales);
        } else if (rawRefund.signum() > 0) {
            confirmedRefund = scale2(rawRefund.min(sales));
            refunded = true;
        }

        BigDecimal netSales = scale2(sales.subtract(confirmedRefund).max(BigDecimal.ZERO));

        // Immutable per-order financial policy snapshot (commissionRate, taxRate, commissionTaxRate)
        Map<String, Object> orderPolicy = paymentPolicyService != null
                ? paymentPolicyService.forOrder(p.getOrderId())
                : Collections.emptyMap();
        BigDecimal commissionRate = extractRate(orderPolicy, "commissionRate", DEFAULT_COMMISSION_RATE);
        BigDecimal salesTaxRate = extractRate(orderPolicy, "taxRate", DEFAULT_TAX_RATE);
        BigDecimal commissionTaxRate = extractRate(orderPolicy, "commissionTaxRate",
                financialGovernanceService != null ? financialGovernanceService.commissionTaxRate() : DEFAULT_COMMISSION_TAX_RATE);

        // Total platform fee proportional to non-refunded sales (consistent with RoyaltyRefundService)
        BigDecimal recordedFee = p.getPlatformFee() != null ? p.getPlatformFee() : BigDecimal.ZERO;
        BigDecimal effectiveTotalFee;
        if (netSales.signum() == 0) {
            effectiveTotalFee = ZERO;
        } else if (recordedFee.signum() > 0 && sales.signum() > 0) {
            effectiveTotalFee = scale2(recordedFee.multiply(netSales).divide(sales, 2, RoundingMode.HALF_UP));
        } else {
            effectiveTotalFee = scale2(netSales.multiply(commissionRate));
        }

        // Split total platform fee into base commission + GST on commission (matching FinancialDocumentService)
        BigDecimal baseCommission = effectiveTotalFee.divide(BigDecimal.ONE.add(commissionTaxRate), 2, RoundingMode.HALF_UP);
        BigDecimal commissionTax = scale2(effectiveTotalFee.subtract(baseCommission).max(BigDecimal.ZERO));

        // Instructor royalty before TDS & applicable withholding tax (matching InstructorPayoutService)
        BigDecimal royaltyBeforeTds = scale2(netSales.subtract(effectiveTotalFee).max(BigDecimal.ZERO));
        BigDecimal safeWithholdingRate = withholdingRate != null && withholdingRate.signum() > 0 ? withholdingRate : BigDecimal.ZERO;
        BigDecimal withholdingTax = scale2(royaltyBeforeTds.multiply(safeWithholdingRate));

        // Total taxes & exact reconciled net earnings: sales - refunds - commission - taxes
        BigDecimal totalTaxes = scale2(commissionTax.add(withholdingTax));
        BigDecimal netEarnings = scale2(sales.subtract(confirmedRefund).subtract(baseCommission).subtract(totalTaxes));

        // Informational GST included in tax-inclusive checkout price
        BigDecimal taxExclusiveBase = netSales.divide(BigDecimal.ONE.add(salesTaxRate), 2, RoundingMode.HALF_UP);
        BigDecimal inclusiveGst = scale2(netSales.subtract(taxExclusiveBase).max(BigDecimal.ZERO));

        return new TransactionAccounting(
                sales, confirmedRefund, pendingRefund, baseCommission,
                commissionTax, withholdingTax, totalTaxes, netEarnings, inclusiveGst, refunded);
    }

    private void validateRole(User currentUser) {
        if (currentUser == null || currentUser.getId() == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        boolean isAdmin = "admin".equalsIgnoreCase(currentUser.getRole());
        boolean isInstructor = "instructor".equalsIgnoreCase(currentUser.getRole());
        if (!isAdmin && !isInstructor) {
            throw new AccessDeniedException("Access denied: only instructors or admins can view earnings summary");
        }
        if (!isAdmin && !"active".equalsIgnoreCase(currentUser.getAccountStatus())) {
            throw new AccessDeniedException("Access denied: instructor account is not active");
        }
    }

    private Set<Integer> resolveAuthorizedCourseIds(User currentUser, Integer requestedCourseId) {
        boolean isAdmin = "admin".equalsIgnoreCase(currentUser.getRole());

        if (requestedCourseId != null) {
            Course course = courseRepository.findById(requestedCourseId)
                    .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + requestedCourseId));
            boolean isOwner = course.getInstructor() != null && currentUser.getId().equals(course.getInstructor().getId());
            boolean isCoInstructor = courseInstructorRepository.existsByCourseIdAndInstructorId(requestedCourseId, currentUser.getId());
            if (!isAdmin && !isOwner && !isCoInstructor) {
                throw new AccessDeniedException("Access denied: you cannot view earnings for another instructor's course (DR-05)");
            }
            return Collections.singleton(requestedCourseId);
        }

        if (isAdmin) {
            return courseRepository.findAll().stream()
                    .map(Course::getId)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        }

        Set<Integer> ids = new LinkedHashSet<>();
        for (Course c : courseRepository.findByInstructorIdOrderByIdAsc(currentUser.getId())) {
            if (c != null && c.getId() != null) {
                ids.add(c.getId());
            }
        }
        for (CourseInstructor ci : courseInstructorRepository.findByInstructorId(currentUser.getId())) {
            if (ci != null && ci.getCourse() != null && ci.getCourse().getId() != null) {
                ids.add(ci.getCourse().getId());
            }
        }
        return ids;
    }

    private Map<Integer, InstructorEarning> loadEarningMap(User currentUser, Integer courseId) {
        List<InstructorEarning> list;
        if (courseId != null) {
            list = instructorEarningRepository.findByCourseIdOrderByCreatedAtDesc(courseId);
        } else if ("admin".equalsIgnoreCase(currentUser.getRole())) {
            list = instructorEarningRepository.findAll();
        } else {
            list = instructorEarningRepository.findByInstructorIdOrderByCreatedAtDesc(currentUser.getId());
        }
        Map<Integer, InstructorEarning> map = new HashMap<>();
        for (InstructorEarning ie : list) {
            if (ie != null && ie.getPayment() != null && ie.getPayment().getId() != null) {
                map.putIfAbsent(ie.getPayment().getId(), ie);
            }
        }
        return map;
    }

    private record DateWindow(LocalDateTime start, LocalDateTime end) {
    }

    private static String normalizePeriod(String period, String startDateStr, String endDateStr) {
        if ((startDateStr != null && !startDateStr.isBlank()) || (endDateStr != null && !endDateStr.isBlank())) {
            return (period == null || period.isBlank() || "ALL".equalsIgnoreCase(period)) ? "CUSTOM" : period.trim().toUpperCase(Locale.ROOT);
        }
        if (period == null || period.isBlank()) {
            return "ALL";
        }
        String upper = period.trim().toUpperCase(Locale.ROOT);
        Set<String> allowed = Set.of("ALL", "TODAY", "7D", "30D", "90D", "MTD", "QTD", "YTD", "1Y", "CUSTOM");
        if (!allowed.contains(upper)) {
            throw new IllegalArgumentException("Unsupported period: " + period + ". Allowed values: " + allowed);
        }
        return upper;
    }

    private static DateWindow resolveDateWindow(String period, String startDateStr, String endDateStr) {
        LocalDate today = LocalDate.now();
        LocalDateTime nowEnd = today.atTime(LocalTime.MAX);

        if ("CUSTOM".equals(period)) {
            LocalDateTime start = parseDateTime(startDateStr, false);
            LocalDateTime end = parseDateTime(endDateStr, true);
            if (start != null && end != null && start.isAfter(end)) {
                throw new IllegalArgumentException("startDate must be before or equal to endDate");
            }
            return new DateWindow(start, end);
        }

        return switch (period) {
            case "TODAY" -> new DateWindow(today.atStartOfDay(), nowEnd);
            case "7D" -> new DateWindow(today.minusDays(6).atStartOfDay(), nowEnd);
            case "30D" -> new DateWindow(today.minusDays(29).atStartOfDay(), nowEnd);
            case "90D" -> new DateWindow(today.minusDays(89).atStartOfDay(), nowEnd);
            case "MTD" -> new DateWindow(today.withDayOfMonth(1).atStartOfDay(), nowEnd);
            case "QTD" -> {
                int firstMonthOfQuarter = ((today.getMonthValue() - 1) / 3) * 3 + 1;
                yield new DateWindow(LocalDate.of(today.getYear(), firstMonthOfQuarter, 1).atStartOfDay(), nowEnd);
            }
            case "YTD" -> new DateWindow(LocalDate.of(today.getYear(), 1, 1).atStartOfDay(), nowEnd);
            case "1Y" -> new DateWindow(today.minusYears(1).plusDays(1).atStartOfDay(), nowEnd);
            default -> new DateWindow(null, null);
        };
    }

    private static String normalizeGroupBy(String groupBy, String period) {
        if (groupBy == null || groupBy.isBlank()) {
            return switch (period) {
                case "TODAY", "7D", "30D", "MTD" -> "DAY";
                case "90D", "QTD" -> "WEEK";
                default -> "MONTH";
            };
        }
        String upper = groupBy.trim().toUpperCase(Locale.ROOT);
        if (!"DAY".equals(upper) && !"WEEK".equals(upper) && !"MONTH".equals(upper)) {
            throw new IllegalArgumentException("Unsupported groupBy: " + groupBy + ". Allowed values: DAY, WEEK, MONTH.");
        }
        return upper;
    }

    private static String formatBucket(LocalDateTime timestamp, String groupBy) {
        LocalDate d = timestamp != null ? timestamp.toLocalDate() : LocalDate.now();
        return switch (groupBy) {
            case "DAY" -> d.toString();
            case "WEEK" -> {
                WeekFields wf = WeekFields.ISO;
                int week = d.get(wf.weekOfWeekBasedYear());
                int year = d.get(wf.weekBasedYear());
                yield String.format(Locale.ROOT, "%04d-W%02d", year, week);
            }
            default -> String.format(Locale.ROOT, "%04d-%02d", d.getYear(), d.getMonthValue());
        };
    }

    private static LocalDateTime parseDateTime(String input, boolean endOfDay) {
        if (input == null || input.trim().isEmpty()) {
            return null;
        }
        String trimmed = input.trim();
        try {
            LocalDate date = LocalDate.parse(trimmed);
            return endOfDay ? date.atTime(LocalTime.MAX) : date.atStartOfDay();
        } catch (DateTimeParseException ignored) {
        }
        try {
            return LocalDateTime.parse(trimmed);
        } catch (DateTimeParseException ignored) {
        }
        throw new IllegalArgumentException("Invalid date format: " + input + ". Expected yyyy-MM-dd or ISO-8601 date-time.");
    }

    private static BigDecimal extractRate(Map<String, Object> map, String key, BigDecimal fallback) {
        if (map == null || !map.containsKey(key) || map.get(key) == null) {
            return fallback;
        }
        try {
            return new BigDecimal(map.get(key).toString());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static BigDecimal scale2(BigDecimal val) {
        return (val != null ? val : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    private record TransactionAccounting(
            BigDecimal sales,
            BigDecimal refunds,
            BigDecimal pendingRefunds,
            BigDecimal baseCommission,
            BigDecimal commissionTax,
            BigDecimal withholdingTax,
            BigDecimal totalTaxes,
            BigDecimal netEarnings,
            BigDecimal inclusiveSalesGst,
            boolean refunded) {
    }

    private static final class CourseAccumulator {
        private final Integer courseId;
        private final String courseTitle;
        private long confirmedCount;
        private long refundedCount;
        private BigDecimal sales = ZERO;
        private BigDecimal refunds = ZERO;
        private BigDecimal pendingRefunds = ZERO;
        private BigDecimal commission = ZERO;
        private BigDecimal commissionTax = ZERO;
        private BigDecimal withholdingTax = ZERO;
        private BigDecimal taxes = ZERO;
        private BigDecimal netEarnings = ZERO;

        private CourseAccumulator(Integer courseId, String courseTitle) {
            this.courseId = courseId;
            this.courseTitle = courseTitle;
        }

        private void record(TransactionAccounting calc) {
            this.confirmedCount++;
            if (calc.refunded) {
                this.refundedCount++;
            }
            this.sales = this.sales.add(calc.sales);
            this.refunds = this.refunds.add(calc.refunds);
            this.pendingRefunds = this.pendingRefunds.add(calc.pendingRefunds);
            this.commission = this.commission.add(calc.baseCommission);
            this.commissionTax = this.commissionTax.add(calc.commissionTax);
            this.withholdingTax = this.withholdingTax.add(calc.withholdingTax);
            this.taxes = this.taxes.add(calc.totalTaxes);
            this.netEarnings = this.netEarnings.add(calc.netEarnings);
        }

        private CourseEarningsBreakdownDto toDto(BigDecimal grandNetEarnings) {
            CourseEarningsBreakdownDto dto = new CourseEarningsBreakdownDto();
            dto.setCourseId(courseId);
            dto.setCourseTitle(courseTitle);
            dto.setConfirmedSalesCount(confirmedCount);
            dto.setRefundedCount(refundedCount);
            dto.setSales(scale2(sales));
            dto.setRefunds(scale2(refunds));
            dto.setPendingRefunds(scale2(pendingRefunds));
            dto.setCommission(scale2(commission));
            dto.setCommissionTax(scale2(commissionTax));
            dto.setWithholdingTax(scale2(withholdingTax));
            dto.setTaxes(scale2(taxes));
            dto.setNetEarnings(scale2(netEarnings));
            double share = (grandNetEarnings != null && grandNetEarnings.signum() > 0)
                    ? Math.round((netEarnings.doubleValue() * 100.0 / grandNetEarnings.doubleValue()) * 10.0) / 10.0
                    : 0.0;
            dto.setShareOfTotalEarningsPercentage(share);
            return dto;
        }
    }

    private static final class PeriodAccumulator {
        private final String periodLabel;
        private long transactionCount;
        private long refundedCount;
        private BigDecimal sales = ZERO;
        private BigDecimal refunds = ZERO;
        private BigDecimal commission = ZERO;
        private BigDecimal taxes = ZERO;
        private BigDecimal netEarnings = ZERO;

        private PeriodAccumulator(String periodLabel) {
            this.periodLabel = periodLabel;
        }

        private void record(TransactionAccounting calc) {
            this.transactionCount++;
            if (calc.refunded) {
                this.refundedCount++;
            }
            this.sales = this.sales.add(calc.sales);
            this.refunds = this.refunds.add(calc.refunds);
            this.commission = this.commission.add(calc.baseCommission);
            this.taxes = this.taxes.add(calc.totalTaxes);
            this.netEarnings = this.netEarnings.add(calc.netEarnings);
        }

        private EarningsPeriodPointDto toDto() {
            return new EarningsPeriodPointDto(
                    periodLabel,
                    transactionCount,
                    refundedCount,
                    scale2(sales),
                    scale2(refunds),
                    scale2(commission),
                    scale2(taxes),
                    scale2(netEarnings));
        }
    }
}
