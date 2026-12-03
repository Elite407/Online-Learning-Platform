package com.olp.service;

import com.olp.dto.AiPerformanceSummaryResponse;
import com.olp.dto.AiPerformanceSummaryReviewRequest;
import com.olp.dto.CourseProgressResponse;
import com.olp.dto.MissedQuestionMetricDto;
import com.olp.dto.MissedTopicMetricDto;
import com.olp.dto.MissedTopicsAiFeedDto;
import com.olp.entity.Course;
import com.olp.entity.Enrollment;
import com.olp.entity.Quiz;
import com.olp.entity.QuizAttempt;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.EnrollmentRepository;
import com.olp.repository.QuizAttemptRepository;
import com.olp.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Step 69 (FR-I54) & Step 68 (FR-I55):
 * Generates AI Performance Trend Summaries reusing {@link InstructorMissedTopicsService#getMissedTopicsAiFeed}
 * plus anonymized cohort enrollment/pass/completion/at-risk aggregates.
 *
 * CRITICAL PRIVACY RULE: Never sends student names, emails, or student IDs to Python or the LLM.
 * Routes instructor edits, acceptance, or discard through the FR-I55 review gate.
 */
@Service
public class InstructorAnalyticsSummaryService {

    private static final double AT_RISK_COMPLETION_THRESHOLD = 40.0;
    private static final double DEFAULT_PASS_PERCENTAGE = 50.0;

    private final InstructorMissedTopicsService missedTopicsService;
    private final InstructorAiProvider aiProvider;
    private final CourseRepository courseRepository;
    private final CourseInstructorRepository courseInstructorRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final CourseProgressService courseProgressService;
    private final UserRepository userRepository;

    /**
     * Caches latest generated summary per course+instructor (supports refresh=true) and stores summaries by ID for FR-I55 review.
     */
    private final Map<String, StagedSummary> latestByCourseAndUser = new ConcurrentHashMap<>();
    private final Map<String, StagedSummary> summariesById = new ConcurrentHashMap<>();

    public InstructorAnalyticsSummaryService(
            InstructorMissedTopicsService missedTopicsService,
            InstructorAiProvider aiProvider,
            CourseRepository courseRepository,
            CourseInstructorRepository courseInstructorRepository,
            EnrollmentRepository enrollmentRepository,
            QuizAttemptRepository quizAttemptRepository,
            CourseProgressService courseProgressService,
            UserRepository userRepository) {
        this.missedTopicsService = missedTopicsService;
        this.aiProvider = aiProvider;
        this.courseRepository = courseRepository;
        this.courseInstructorRepository = courseInstructorRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.quizAttemptRepository = quizAttemptRepository;
        this.courseProgressService = courseProgressService;
        this.userRepository = userRepository;
    }

    public User resolveUser(Authentication authentication) {
        if (authentication == null || authentication.getPrincipal() == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        if (authentication.getPrincipal() instanceof User user) {
            return user;
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new InvalidCredentialsException("User not found"));
    }

    /**
     * Step 69 / FR-I54: Returns an "AI-generated" cohort performance trend summary (DRAFT until reviewed via FR-I55).
     * Supports `refresh=true` to bypass cached drafts and recompute fresh anonymized cohort metrics.
     */
    @Transactional(readOnly = true)
    public AiPerformanceSummaryResponse getPerformanceTrendSummary(
            User currentUser,
            Integer courseId,
            boolean refresh,
            String assessmentType,
            Boolean publishedOnly) {

        Course course = validateAndResolveCourseAccess(currentUser, courseId);
        String cacheKey = buildCacheKey(course.getId(), currentUser.getId(), assessmentType, publishedOnly);

        if (!refresh) {
            StagedSummary cached = latestByCourseAndUser.get(cacheKey);
            if (cached != null && !"DISCARDED".equals(cached.response().getReviewStatus())) {
                AiPerformanceSummaryResponse copy = copySummary(cached.response());
                copy.setCached(true);
                return copy;
            }
        }

        MissedTopicsAiFeedDto aiFeed = missedTopicsService.getMissedTopicsAiFeed(
                currentUser,
                course.getId(),
                5,
                assessmentType,
                null,
                null,
                null,
                publishedOnly
        );

        Map<String, Object> anonymizedMetrics = buildAnonymizedMetrics(course, aiFeed, Boolean.TRUE.equals(publishedOnly));

        InstructorAiProvider.PerformanceSummaryResult aiResult = aiProvider.summarizePerformanceTrends(
                new InstructorAiProvider.PerformanceSummaryCommand(course.getTitle(), anonymizedMetrics)
        );

        String summaryId = UUID.randomUUID().toString();
        AiPerformanceSummaryResponse response = new AiPerformanceSummaryResponse();
        response.setSummaryId(summaryId);
        response.setCourseId(course.getId());
        response.setCourseTitle(course.getTitle());
        response.setLabel(aiResult != null && aiResult.label() != null && !aiResult.label().isBlank()
                ? aiResult.label()
                : "AI-generated");
        response.setReviewStatus("DRAFT");
        response.setMode(aiResult != null ? aiResult.mode() : "UNKNOWN");
        response.setDegraded(aiResult != null && aiResult.degraded());
        response.setNotice(aiResult != null ? aiResult.notice() : null);
        response.setCached(false);
        response.setGeneratedAt(LocalDateTime.now());
        response.setStrengths(aiResult != null ? aiResult.strengths() : List.of());
        response.setWeakTopics(aiResult != null ? aiResult.weakTopics() : List.of());
        response.setAtRiskSummary(aiResult != null ? aiResult.atRiskSummary() : "");
        response.setRecommendedActions(aiResult != null ? aiResult.recommendedActions() : List.of());
        response.setAnonymizedMetrics(anonymizedMetrics);

        StagedSummary staged = new StagedSummary(course.getId(), currentUser.getId(), cacheKey, response);
        summariesById.put(summaryId, staged);
        latestByCourseAndUser.put(cacheKey, staged);

        return copySummary(response);
    }

    /**
     * Step 68 & 69 / FR-I55: Review gate for an AI performance summary (EDIT / ACCEPT / DISCARD).
     */
    @Transactional(readOnly = true)
    public AiPerformanceSummaryResponse reviewPerformanceSummary(
            User currentUser,
            String summaryId,
            AiPerformanceSummaryReviewRequest request) {

        if (summaryId == null || summaryId.isBlank()) {
            throw new IllegalArgumentException("summaryId is required");
        }
        if (request == null || request.getDecision() == null || request.getDecision().isBlank()) {
            throw new IllegalArgumentException("Review decision is required (EDIT, ACCEPT, or DISCARD)");
        }

        StagedSummary staged = summariesById.get(summaryId.trim());
        if (staged == null) {
            throw new ResourceNotFoundException("AI performance summary not found: " + summaryId);
        }
        validateAndResolveCourseAccess(currentUser, staged.courseId());

        AiPerformanceSummaryResponse summary = staged.response();
        String decision = request.getDecision().trim().toUpperCase();

        if (request.getStrengths() != null) {
            summary.setStrengths(request.getStrengths());
        }
        if (request.getWeakTopics() != null) {
            summary.setWeakTopics(request.getWeakTopics());
        }
        if (request.getAtRiskSummary() != null) {
            summary.setAtRiskSummary(request.getAtRiskSummary());
        }
        if (request.getRecommendedActions() != null) {
            summary.setRecommendedActions(request.getRecommendedActions());
        }
        if (request.getInstructorNotes() != null) {
            summary.setInstructorNotes(request.getInstructorNotes());
        }

        switch (decision) {
            case "EDIT" -> {
                if ("DISCARDED".equals(summary.getReviewStatus())) {
                    throw new IllegalStateException("Discarded summary cannot be edited");
                }
                summary.setReviewStatus("DRAFT");
            }
            case "ACCEPT" -> {
                if ("DISCARDED".equals(summary.getReviewStatus())) {
                    throw new IllegalStateException("Discarded summary cannot be accepted");
                }
                summary.setReviewStatus("ACCEPTED");
                summary.setReviewedAt(LocalDateTime.now());
            }
            case "DISCARD" -> {
                summary.setReviewStatus("DISCARDED");
                summary.setReviewedAt(LocalDateTime.now());
                latestByCourseAndUser.remove(staged.cacheKey(), staged);
            }
            default -> throw new IllegalArgumentException(
                    "Invalid review decision: " + decision + ". Allowed: EDIT, ACCEPT, DISCARD");
        }

        summary.setLabel("AI-generated");
        summary.setCached(false);
        return copySummary(summary);
    }

    /**
     * Builds a strictly anonymized metrics map containing ONLY aggregate counts, rates, and topic summaries.
     * Student IDs are used solely inside local Sets to compute anonymized counts and are NEVER placed in the map.
     */
    private Map<String, Object> buildAnonymizedMetrics(Course course, MissedTopicsAiFeedDto aiFeed, boolean publishedOnly) {
        List<Enrollment> enrollments = enrollmentRepository.findByCourseId(course.getId());
        if (enrollments == null) {
            enrollments = List.of();
        }
        int totalEnrolled = enrollments.size();

        double completionSum = 0.0;
        int completedCourseCount = 0;
        Set<Integer> internalAtRiskStudentIds = new HashSet<>();

        for (Enrollment enrollment : enrollments) {
            if (enrollment == null || enrollment.getStudent() == null || enrollment.getStudent().getId() == null) {
                continue;
            }
            Integer studentId = enrollment.getStudent().getId();
            double pct = 0.0;
            try {
                CourseProgressResponse progress = courseProgressService.getCourseProgress(studentId, course.getId());
                if (progress != null) {
                    pct = progress.getPercentage();
                }
            } catch (Exception ignored) {
                pct = 0.0;
            }
            completionSum += pct;
            if (pct >= 100.0) {
                completedCourseCount++;
            } else if (pct < AT_RISK_COMPLETION_THRESHOLD) {
                internalAtRiskStudentIds.add(studentId);
            }
        }

        double avgCompletion = totalEnrolled > 0 ? round1(completionSum / totalEnrolled) : 0.0;

        List<QuizAttempt> submittedAttempts = quizAttemptRepository.findAttemptsForPerformanceExport(
                course.getId(), null, publishedOnly, null, null);
        if (submittedAttempts == null) {
            submittedAttempts = List.of();
        }

        int totalQuizAttempts = submittedAttempts.size();
        int passedQuizAttempts = 0;
        int failedQuizAttempts = 0;

        for (QuizAttempt attempt : submittedAttempts) {
            if (attempt == null) {
                continue;
            }
            boolean passed = isAttemptPassed(attempt);
            if (passed) {
                passedQuizAttempts++;
            } else {
                failedQuizAttempts++;
                if (attempt.getStudent() != null && attempt.getStudent().getId() != null) {
                    internalAtRiskStudentIds.add(attempt.getStudent().getId());
                }
            }
        }

        double cohortPassRate = totalQuizAttempts > 0
                ? round1((passedQuizAttempts * 100.0) / totalQuizAttempts)
                : 0.0;

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("totalEnrolledStudents", totalEnrolled);
        metrics.put("completedCourseStudentCount", completedCourseCount);
        metrics.put("averageCourseCompletionPercentage", avgCompletion);
        metrics.put("totalSubmittedQuizAttempts", totalQuizAttempts);
        metrics.put("passedQuizAttemptsCount", passedQuizAttempts);
        metrics.put("failedQuizAttemptsCount", failedQuizAttempts);
        metrics.put("cohortPassRatePercentage", cohortPassRate);
        metrics.put("atRiskStudentCount", internalAtRiskStudentIds.size());

        if (aiFeed != null) {
            metrics.put("totalEvaluatedResponses", aiFeed.getTotalEvaluatedResponses());
            metrics.put("overallCohortAccuracyPercentage", aiFeed.getOverallCohortAccuracyPercentage());
            metrics.put("overallCohortWrongRatePercentage", aiFeed.getOverallCohortWrongRatePercentage());
            metrics.put("priorityReviewTopics", new ArrayList<>(aiFeed.getPriorityReviewTopics()));

            List<Map<String, Object>> weakestTopics = new ArrayList<>();
            for (MissedTopicMetricDto t : aiFeed.getWeakestTopics()) {
                if (t == null) {
                    continue;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("topic", t.getTopic());
                row.put("accuracyPercentage", t.getAccuracyPercentage());
                row.put("wrongRatePercentage", t.getWrongRatePercentage());
                row.put("totalAttempts", t.getTotalAttempts());
                row.put("severity", t.getSeverity());
                weakestTopics.add(row);
            }
            metrics.put("weakestTopics", weakestTopics);

            List<Map<String, Object>> hardestQuestions = new ArrayList<>();
            for (MissedQuestionMetricDto q : aiFeed.getHardestQuestions()) {
                if (q == null) {
                    continue;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("topic", q.getTopic());
                row.put("questionType", q.getQuestionType());
                row.put("accuracyPercentage", q.getAccuracyPercentage());
                row.put("wrongRatePercentage", q.getWrongRatePercentage());
                row.put("possiblyAmbiguous", q.isPossiblyAmbiguous());
                hardestQuestions.add(row);
            }
            metrics.put("hardestQuestions", hardestQuestions);
            metrics.put("flaggedAmbiguousQuestionCount", aiFeed.getFlaggedAmbiguousQuestions().size());
        } else {
            metrics.put("totalEvaluatedResponses", 0L);
            metrics.put("overallCohortAccuracyPercentage", 0.0);
            metrics.put("overallCohortWrongRatePercentage", 0.0);
            metrics.put("priorityReviewTopics", List.of());
            metrics.put("weakestTopics", List.of());
            metrics.put("hardestQuestions", List.of());
            metrics.put("flaggedAmbiguousQuestionCount", 0);
        }

        return metrics;
    }

    private static boolean isAttemptPassed(QuizAttempt attempt) {
        BigDecimal obtained = attempt.getObtainedMarks();
        if (obtained == null) {
            return false;
        }
        Quiz quiz = attempt.getQuiz();
        if (quiz != null && quiz.getPassingMarks() != null && quiz.getPassingMarks().compareTo(BigDecimal.ZERO) > 0) {
            return obtained.compareTo(quiz.getPassingMarks()) >= 0;
        }
        if (quiz != null && quiz.getTotalMarks() != null && quiz.getTotalMarks().compareTo(BigDecimal.ZERO) > 0) {
            double pct = obtained.doubleValue() * 100.0 / quiz.getTotalMarks().doubleValue();
            return pct >= DEFAULT_PASS_PERCENTAGE;
        }
        return obtained.compareTo(BigDecimal.ZERO) > 0;
    }

    private Course validateAndResolveCourseAccess(User currentUser, Integer courseId) {
        if (currentUser == null || currentUser.getId() == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        if (courseId == null) {
            throw new IllegalArgumentException("Course ID is required");
        }
        boolean isAdmin = "admin".equalsIgnoreCase(currentUser.getRole());
        boolean isInstructor = "instructor".equalsIgnoreCase(currentUser.getRole());
        if (!isAdmin && !isInstructor) {
            throw new AccessDeniedException("Access denied: only instructors or admins can access AI performance summaries");
        }
        if (!isAdmin && !"active".equalsIgnoreCase(currentUser.getAccountStatus())) {
            throw new AccessDeniedException("Access denied: instructor account is not active");
        }

        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));
        if (course.isDeleted()) {
            throw new ResourceNotFoundException("Course not found with id: " + courseId);
        }

        boolean isOwner = course.getInstructor() != null && currentUser.getId().equals(course.getInstructor().getId());
        boolean isCoInstructor = courseInstructorRepository.existsByCourseIdAndInstructorId(courseId, currentUser.getId());
        if (!isAdmin && !isOwner && !isCoInstructor) {
            throw new AccessDeniedException("Access denied: you are not an instructor for course " + courseId);
        }
        return course;
    }

    private static String buildCacheKey(Integer courseId, Integer userId, String assessmentType, Boolean publishedOnly) {
        String scope = assessmentType != null && !assessmentType.isBlank() ? assessmentType.trim().toUpperCase() : "ALL";
        return courseId + ":" + userId + ":" + scope + ":" + Boolean.TRUE.equals(publishedOnly);
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static AiPerformanceSummaryResponse copySummary(AiPerformanceSummaryResponse src) {
        AiPerformanceSummaryResponse copy = new AiPerformanceSummaryResponse();
        copy.setSummaryId(src.getSummaryId());
        copy.setCourseId(src.getCourseId());
        copy.setCourseTitle(src.getCourseTitle());
        copy.setLabel(src.getLabel());
        copy.setReviewStatus(src.getReviewStatus());
        copy.setMode(src.getMode());
        copy.setDegraded(src.isDegraded());
        copy.setNotice(src.getNotice());
        copy.setCached(src.isCached());
        copy.setGeneratedAt(src.getGeneratedAt());
        copy.setReviewedAt(src.getReviewedAt());
        copy.setStrengths(src.getStrengths());
        copy.setWeakTopics(src.getWeakTopics());
        copy.setAtRiskSummary(src.getAtRiskSummary());
        copy.setRecommendedActions(src.getRecommendedActions());
        copy.setInstructorNotes(src.getInstructorNotes());
        copy.setAnonymizedMetrics(src.getAnonymizedMetrics());
        return copy;
    }

    private record StagedSummary(Integer courseId, Integer creatorId, String cacheKey, AiPerformanceSummaryResponse response) {
    }
}
