package com.olp.service;

import com.olp.dto.MissedQuestionMetricDto;
import com.olp.dto.MissedTopicMetricDto;
import com.olp.dto.MissedTopicsAiFeedDto;
import com.olp.dto.MissedTopicsAnalyticsResponse;
import com.olp.entity.Course;
import com.olp.entity.EvaluationStatus;
import com.olp.entity.ExamAttemptAnswer;
import com.olp.entity.Question;
import com.olp.entity.QuizAttemptAnswer;
import com.olp.entity.ReportedQuestion;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.ExamAttemptAnswerRepository;
import com.olp.repository.QuizAttemptAnswerRepository;
import com.olp.repository.ReportedQuestionRepository;
import com.olp.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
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
import java.util.stream.Collectors;

/**
 * Step 59 / FR-I46 — Commonly Missed Topics & Questions Analytics Service.
 *
 * Computes per-question accuracy and per-topic/tag wrong rates across submitted quiz and exam
 * attempts using FR-I24 topic metadata, links directly to Question Bank entries, correlates
 * with student-reported questions (FR-I35), flags very low-accuracy questions as possibly
 * ambiguous, and exposes structured data to feed FR-I54 (AI Summary) and FR-I47 (Exports).
 */
@Service
public class InstructorMissedTopicsService {

    public static final int DEFAULT_TOP_N = 10;
    public static final int MAX_TOP_N = 100;
    public static final double DEFAULT_AMBIGUOUS_ACCURACY_THRESHOLD = 30.0;
    public static final int DEFAULT_MIN_ATTEMPTS_FOR_AMBIGUITY = 3;
    private static final String DEFAULT_TOPIC = "Uncategorized";

    private final CourseRepository courseRepository;
    private final CourseInstructorRepository courseInstructorRepository;
    private final QuizAttemptAnswerRepository quizAttemptAnswerRepository;
    private final ExamAttemptAnswerRepository examAttemptAnswerRepository;
    private final ReportedQuestionRepository reportedQuestionRepository;
    private final UserRepository userRepository;

    public InstructorMissedTopicsService(
            CourseRepository courseRepository,
            CourseInstructorRepository courseInstructorRepository,
            QuizAttemptAnswerRepository quizAttemptAnswerRepository,
            ExamAttemptAnswerRepository examAttemptAnswerRepository,
            ReportedQuestionRepository reportedQuestionRepository,
            UserRepository userRepository) {
        this.courseRepository = courseRepository;
        this.courseInstructorRepository = courseInstructorRepository;
        this.quizAttemptAnswerRepository = quizAttemptAnswerRepository;
        this.examAttemptAnswerRepository = examAttemptAnswerRepository;
        this.reportedQuestionRepository = reportedQuestionRepository;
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
     * FR-I46: Full commonly missed topics & questions analytics for an instructor's course.
     */
    @Transactional(readOnly = true)
    public MissedTopicsAnalyticsResponse getMissedTopicsAnalytics(
            User currentUser,
            Integer courseId,
            Integer topN,
            String assessmentType,
            Integer assessmentId,
            String startDateStr,
            String endDateStr,
            Boolean publishedOnly,
            Double ambiguousThreshold,
            Integer minAttempts) {

        Course course = validateAndResolveCourseAccess(currentUser, courseId);

        int safeTopN = clampTopN(topN);
        String scope = normalizeAssessmentType(assessmentType);
        boolean onlyPublished = Boolean.TRUE.equals(publishedOnly);
        double threshold = normalizeThreshold(ambiguousThreshold);
        int minAttemptCount = (minAttempts != null && minAttempts >= 1) ? minAttempts : DEFAULT_MIN_ATTEMPTS_FOR_AMBIGUITY;

        LocalDateTime startDate = parseDateTime(startDateStr, false);
        LocalDateTime endDate = parseDateTime(endDateStr, true);
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("startDate must be before or equal to endDate");
        }

        // Fetch reported question counts for ambiguity correlation (FR-I35)
        Map<Integer, Integer> reportCountsByQuestionId = loadReportedCounts(course.getId());

        // Single-pass aggregation by Question ID
        Map<Integer, QuestionAccumulator> questionMap = new LinkedHashMap<>();

        if ("ALL".equals(scope) || "QUIZ".equals(scope)) {
            Integer quizFilter = "QUIZ".equals(scope) ? assessmentId : null;
            List<QuizAttemptAnswer> quizAnswers = quizAttemptAnswerRepository.findSubmittedAnswersForAnalytics(
                    course.getId(), quizFilter, onlyPublished, startDate, endDate);
            for (QuizAttemptAnswer answer : quizAnswers) {
                if (answer == null || answer.getQuestion() == null || answer.getQuestion().getId() == null) {
                    continue;
                }
                Question q = answer.getQuestion();
                QuestionAccumulator acc = questionMap.computeIfAbsent(q.getId(), id -> new QuestionAccumulator(q));
                acc.recordQuizAnswer(answer);
            }
        }

        if ("ALL".equals(scope) || "EXAM".equals(scope)) {
            Integer examFilter = "EXAM".equals(scope) ? assessmentId : null;
            List<ExamAttemptAnswer> examAnswers = examAttemptAnswerRepository.findSubmittedAnswersForAnalytics(
                    course.getId(), examFilter, onlyPublished, startDate, endDate);
            for (ExamAttemptAnswer answer : examAnswers) {
                if (answer == null || answer.getQuestion() == null || answer.getQuestion().getId() == null) {
                    continue;
                }
                Question q = answer.getQuestion();
                QuestionAccumulator acc = questionMap.computeIfAbsent(q.getId(), id -> new QuestionAccumulator(q));
                acc.recordExamAnswer(answer);
            }
        }

        // Convert accumulated per-question metrics
        List<MissedQuestionMetricDto> allQuestionMetrics = new ArrayList<>();
        Map<String, TopicAccumulator> topicMap = new HashMap<>();
        Map<String, TopicAccumulator> tagMap = new HashMap<>();

        long overallEvaluated = 0L;
        long overallCorrect = 0L;

        for (QuestionAccumulator acc : questionMap.values()) {
            if (acc.totalEvaluated == 0) {
                continue;
            }
            int reportedCount = reportCountsByQuestionId.getOrDefault(acc.question.getId(), 0);
            MissedQuestionMetricDto qDto = acc.toDto(course.getId(), reportedCount, threshold, minAttemptCount);
            allQuestionMetrics.add(qDto);

            overallEvaluated += qDto.getTotalAttempts();
            overallCorrect += qDto.getCorrectCount();

            String primaryTopic = qDto.getTopic();
            topicMap.computeIfAbsent(primaryTopic, TopicAccumulator::new).addQuestion(qDto);

            for (String tag : qDto.getTags()) {
                tagMap.computeIfAbsent(tag, TopicAccumulator::new).addQuestion(qDto);
            }
        }

        // Rank questions: highest wrongRatePercentage first, then highest missedCount, then questionId
        Comparator<MissedQuestionMetricDto> missedQuestionComparator = Comparator
                .comparingDouble(MissedQuestionMetricDto::getWrongRatePercentage).reversed()
                .thenComparing(Comparator.comparingLong(MissedQuestionMetricDto::getMissedCount).reversed())
                .thenComparingInt(MissedQuestionMetricDto::getQuestionId);

        allQuestionMetrics.sort(missedQuestionComparator);

        List<MissedQuestionMetricDto> topMissedQuestions = allQuestionMetrics.stream()
                .limit(safeTopN)
                .collect(Collectors.toList());

        List<MissedQuestionMetricDto> ambiguousQuestions = allQuestionMetrics.stream()
                .filter(MissedQuestionMetricDto::isPossiblyAmbiguous)
                .collect(Collectors.toList());

        // Rank topics & tags: highest wrongRatePercentage first, then highest missedCount, then name
        Comparator<MissedTopicMetricDto> missedTopicComparator = Comparator
                .comparingDouble(MissedTopicMetricDto::getWrongRatePercentage).reversed()
                .thenComparing(Comparator.comparingLong(MissedTopicMetricDto::getMissedCount).reversed())
                .thenComparing(MissedTopicMetricDto::getTopic, String.CASE_INSENSITIVE_ORDER);

        List<MissedTopicMetricDto> allTopics = topicMap.values().stream()
                .map(t -> t.toDto(course.getId(), safeTopN))
                .sorted(missedTopicComparator)
                .collect(Collectors.toList());

        List<MissedTopicMetricDto> topMissedTopics = allTopics.stream()
                .limit(safeTopN)
                .collect(Collectors.toList());

        List<MissedTopicMetricDto> topMissedTags = tagMap.values().stream()
                .map(t -> t.toDto(course.getId(), safeTopN))
                .sorted(missedTopicComparator)
                .limit(safeTopN)
                .collect(Collectors.toList());

        double overallAccuracy = overallEvaluated > 0 ? round1((overallCorrect * 100.0) / overallEvaluated) : 0.0;
        double overallWrongRate = overallEvaluated > 0 ? round1(((overallEvaluated - overallCorrect) * 100.0) / overallEvaluated) : 0.0;

        MissedTopicsAiFeedDto aiFeed = buildAiSummaryFeed(
                course, overallEvaluated, overallAccuracy, overallWrongRate,
                topMissedTopics, topMissedQuestions, ambiguousQuestions);

        MissedTopicsAnalyticsResponse response = new MissedTopicsAnalyticsResponse();
        response.setCourseId(course.getId());
        response.setCourseTitle(course.getTitle());
        response.setAssessmentType(scope);
        response.setAssessmentId(assessmentId);
        response.setPublishedOnly(onlyPublished);
        response.setStartDate(startDateStr);
        response.setEndDate(endDateStr);
        response.setTopN(safeTopN);
        response.setAmbiguousAccuracyThreshold(threshold);
        response.setMinAttemptsForAmbiguityFlag(minAttemptCount);
        response.setTotalQuestionsAnalyzed(allQuestionMetrics.size());
        response.setTotalTopicsAnalyzed(allTopics.size());
        response.setTotalEvaluatedResponses(overallEvaluated);
        response.setOverallAccuracyPercentage(overallAccuracy);
        response.setOverallWrongRatePercentage(overallWrongRate);
        response.setAmbiguousQuestionsCount(ambiguousQuestions.size());
        response.setTopMissedTopics(topMissedTopics);
        response.setTopMissedTags(topMissedTags);
        response.setTopMissedQuestions(topMissedQuestions);
        response.setPossiblyAmbiguousQuestions(ambiguousQuestions);
        response.setAiSummaryFeed(aiFeed);

        return response;
    }

    /**
     * FR-I46: List top N missed questions (or only possibly ambiguous questions) with links to FR-I24 Question Bank.
     */
    @Transactional(readOnly = true)
    public List<MissedQuestionMetricDto> getMissedQuestions(
            User currentUser,
            Integer courseId,
            Integer topN,
            String assessmentType,
            Integer assessmentId,
            String startDateStr,
            String endDateStr,
            Boolean publishedOnly,
            Boolean ambiguousOnly,
            Double ambiguousThreshold,
            Integer minAttempts) {

        MissedTopicsAnalyticsResponse analytics = getMissedTopicsAnalytics(
                currentUser, courseId, topN, assessmentType, assessmentId,
                startDateStr, endDateStr, publishedOnly, ambiguousThreshold, minAttempts);

        if (Boolean.TRUE.equals(ambiguousOnly)) {
            return analytics.getPossiblyAmbiguousQuestions().stream()
                    .limit(analytics.getTopN())
                    .collect(Collectors.toList());
        }
        return analytics.getTopMissedQuestions();
    }

    /**
     * Reusable entry point for FR-I54 (AI Summary) and FR-I47 (Performance Report Export).
     */
    @Transactional(readOnly = true)
    public MissedTopicsAiFeedDto getMissedTopicsAiFeed(
            User currentUser,
            Integer courseId,
            Integer topN,
            String assessmentType,
            Integer assessmentId,
            String startDateStr,
            String endDateStr,
            Boolean publishedOnly) {

        MissedTopicsAnalyticsResponse analytics = getMissedTopicsAnalytics(
                currentUser, courseId, topN != null ? topN : 5, assessmentType, assessmentId,
                startDateStr, endDateStr, publishedOnly, DEFAULT_AMBIGUOUS_ACCURACY_THRESHOLD,
                DEFAULT_MIN_ATTEMPTS_FOR_AMBIGUITY);
        return analytics.getAiSummaryFeed();
    }

    // =========================================================================
    // Internal Helpers & Accumulators
    // =========================================================================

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
            throw new AccessDeniedException("Access denied: only instructors or admins can view missed-topic analytics");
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
            throw new AccessDeniedException("Access denied: you are not an instructor for course " + courseId + " (DR-05)");
        }
        return course;
    }

    private Map<Integer, Integer> loadReportedCounts(Integer courseId) {
        List<ReportedQuestion> reports = reportedQuestionRepository.findByCourseId(courseId);
        if (reports == null || reports.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Integer, Integer> counts = new HashMap<>();
        for (ReportedQuestion rq : reports) {
            if (rq != null && rq.getQuestionId() != null) {
                int c = rq.getReportCount() != null ? rq.getReportCount() : 1;
                counts.merge(rq.getQuestionId(), c, Integer::sum);
            }
        }
        return counts;
    }

    private MissedTopicsAiFeedDto buildAiSummaryFeed(
            Course course,
            long totalEvaluatedResponses,
            double overallAccuracy,
            double overallWrongRate,
            List<MissedTopicMetricDto> topMissedTopics,
            List<MissedQuestionMetricDto> topMissedQuestions,
            List<MissedQuestionMetricDto> ambiguousQuestions) {

        MissedTopicsAiFeedDto feed = new MissedTopicsAiFeedDto();
        feed.setCourseId(course.getId());
        feed.setCourseTitle(course.getTitle());
        feed.setGeneratedAt(LocalDateTime.now());
        feed.setTotalEvaluatedResponses(totalEvaluatedResponses);
        feed.setOverallCohortAccuracyPercentage(overallAccuracy);
        feed.setOverallCohortWrongRatePercentage(overallWrongRate);

        List<MissedTopicMetricDto> weakest = topMissedTopics.stream().limit(5).collect(Collectors.toList());
        List<MissedQuestionMetricDto> hardest = topMissedQuestions.stream().limit(5).collect(Collectors.toList());
        List<MissedQuestionMetricDto> flagged = ambiguousQuestions.stream().limit(10).collect(Collectors.toList());

        feed.setWeakestTopics(weakest);
        feed.setHardestQuestions(hardest);
        feed.setFlaggedAmbiguousQuestions(flagged);
        feed.setPriorityReviewTopics(weakest.stream()
                .filter(t -> t.getWrongRatePercentage() >= 30.0)
                .map(MissedTopicMetricDto::getTopic)
                .collect(Collectors.toList()));

        if (totalEvaluatedResponses == 0) {
            feed.setSummaryNarrative("No evaluated quiz or exam responses are available yet for " + course.getTitle() + ".");
        } else {
            StringBuilder sb = new StringBuilder();
            sb.append("Across ").append(totalEvaluatedResponses)
              .append(" evaluated responses in \"").append(course.getTitle())
              .append("\", cohort accuracy is ").append(overallAccuracy)
              .append("% (wrong rate ").append(overallWrongRate).append("%).");

            if (!weakest.isEmpty()) {
                MissedTopicMetricDto worst = weakest.get(0);
                sb.append(" Highest-miss topic: \"").append(worst.getTopic())
                  .append("\" (").append(worst.getWrongRatePercentage())
                  .append("% wrong rate across ").append(worst.getTotalAttempts()).append(" attempts).");
            }
            if (!flagged.isEmpty()) {
                sb.append(" ").append(flagged.size())
                  .append(flagged.size() == 1 ? " question is" : " questions are")
                  .append(" flagged as possibly ambiguous and recommended for instructor review.");
            }
            feed.setSummaryNarrative(sb.toString());
        }
        return feed;
    }

    private static int clampTopN(Integer topN) {
        if (topN == null) {
            return DEFAULT_TOP_N;
        }
        return Math.max(1, Math.min(MAX_TOP_N, topN));
    }

    private static String normalizeAssessmentType(String assessmentType) {
        if (assessmentType == null || assessmentType.isBlank()) {
            return "ALL";
        }
        String upper = assessmentType.trim().toUpperCase(Locale.ROOT);
        if (!"ALL".equals(upper) && !"QUIZ".equals(upper) && !"EXAM".equals(upper)) {
            throw new IllegalArgumentException("Invalid assessmentType: " + assessmentType + ". Expected ALL, QUIZ, or EXAM.");
        }
        return upper;
    }

    private static double normalizeThreshold(Double ambiguousThreshold) {
        if (ambiguousThreshold == null) {
            return DEFAULT_AMBIGUOUS_ACCURACY_THRESHOLD;
        }
        if (ambiguousThreshold < 0.0 || ambiguousThreshold > 100.0) {
            throw new IllegalArgumentException("ambiguousThreshold must be between 0 and 100");
        }
        return ambiguousThreshold;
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

    private static List<String> parseTags(String rawTags) {
        if (rawTags == null || rawTags.isBlank()) {
            return Collections.emptyList();
        }
        Set<String> cleaned = new LinkedHashSet<>();
        for (String part : rawTags.split("[,;|]")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                cleaned.add(trimmed);
            }
        }
        return new ArrayList<>(cleaned);
    }

    private static String resolveSeverity(double wrongRate) {
        if (wrongRate >= 60.0) return "CRITICAL";
        if (wrongRate >= 40.0) return "HIGH";
        if (wrongRate >= 25.0) return "MODERATE";
        return "LOW";
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static final class QuestionAccumulator {
        private final Question question;
        private boolean seenInQuiz;
        private boolean seenInExam;
        private long totalEvaluated;
        private long correctCount;
        private long partialCount;
        private long incorrectCount;
        private long unansweredCount;
        private long pendingGradingCount;
        private double sumAwardedMarks;
        private double sumMaxMarks;

        private QuestionAccumulator(Question question) {
            this.question = question;
        }

        private void recordQuizAnswer(QuizAttemptAnswer answer) {
            this.seenInQuiz = true;
            EvaluationStatus status = answer.getEvaluationStatus();
            if (status == EvaluationStatus.MANUAL_GRADING_REQUIRED) {
                this.pendingGradingCount++;
                return;
            }

            double awarded = answer.getAwardedMarks() != null ? answer.getAwardedMarks().doubleValue() : 0.0;
            double max = answer.getMaxMarks() != null && answer.getMaxMarks().compareTo(BigDecimal.ZERO) > 0
                    ? answer.getMaxMarks().doubleValue()
                    : (question.getDefaultMarks() != null ? question.getDefaultMarks().doubleValue() : 1.0);

            this.totalEvaluated++;
            this.sumAwardedMarks += Math.max(0.0, awarded);
            this.sumMaxMarks += Math.max(0.0, max);

            if (status == EvaluationStatus.CORRECT) {
                this.correctCount++;
            } else if (status == EvaluationStatus.PARTIALLY_CORRECT) {
                this.partialCount++;
            } else if (status == EvaluationStatus.UNANSWERED) {
                this.unansweredCount++;
            } else if (status == EvaluationStatus.INCORRECT || status == EvaluationStatus.INVALID_SUBMISSION) {
                this.incorrectCount++;
            } else {
                // EVALUATED_UNPUBLISHED or PUBLISHED: derive correctness from marks
                if (max > 0.0 && awarded >= max - 0.001) {
                    this.correctCount++;
                } else if (awarded > 0.0) {
                    this.partialCount++;
                } else if (answer.getSubmittedAnswer() == null || answer.getSubmittedAnswer().isBlank()) {
                    this.unansweredCount++;
                } else {
                    this.incorrectCount++;
                }
            }
        }

        private void recordExamAnswer(ExamAttemptAnswer answer) {
            this.seenInExam = true;
            double max = question.getDefaultMarks() != null && question.getDefaultMarks().compareTo(BigDecimal.ZERO) > 0
                    ? question.getDefaultMarks().doubleValue()
                    : 1.0;

            if (answer.getMarksAwarded() == null) {
                if (answer.getAnswerText() == null || answer.getAnswerText().isBlank()) {
                    this.totalEvaluated++;
                    this.unansweredCount++;
                    this.sumMaxMarks += max;
                } else {
                    this.pendingGradingCount++;
                }
                return;
            }

            double awarded = answer.getMarksAwarded().doubleValue();
            this.totalEvaluated++;
            this.sumAwardedMarks += Math.max(0.0, awarded);
            this.sumMaxMarks += max;

            if (awarded >= max - 0.001) {
                this.correctCount++;
            } else if (awarded > 0.0) {
                this.partialCount++;
            } else if (answer.getAnswerText() == null || answer.getAnswerText().isBlank()) {
                this.unansweredCount++;
            } else {
                this.incorrectCount++;
            }
        }

        private MissedQuestionMetricDto toDto(
                Integer courseId,
                int reportedCount,
                double ambiguousThreshold,
                int minAttempts) {

            long missed = totalEvaluated - correctCount;
            double accuracy = totalEvaluated > 0 ? round1((correctCount * 100.0) / totalEvaluated) : 0.0;
            double wrongRate = totalEvaluated > 0 ? round1((missed * 100.0) / totalEvaluated) : 0.0;
            double avgMarksPct = sumMaxMarks > 0.0 ? round1((sumAwardedMarks * 100.0) / sumMaxMarks) : 0.0;

            List<String> ambiguityReasons = new ArrayList<>();
            boolean lowAccuracyFlag = totalEvaluated >= minAttempts && accuracy <= ambiguousThreshold;
            if (lowAccuracyFlag) {
                ambiguityReasons.add(String.format(
                        Locale.ROOT,
                        "Very low cohort accuracy (%.1f%% across %d attempts; threshold %.1f%%)",
                        accuracy, totalEvaluated, ambiguousThreshold));
            }
            if (reportedCount > 0 && accuracy <= 50.0) {
                ambiguityReasons.add(String.format(
                        Locale.ROOT,
                        "Reported by %d student%s with %.1f%% cohort accuracy",
                        reportedCount, reportedCount == 1 ? "" : "s", accuracy));
            }

            MissedQuestionMetricDto dto = new MissedQuestionMetricDto();
            dto.setQuestionId(question.getId());
            dto.setQuestionText(question.getQuestionText());
            dto.setQuestionType(question.getQuestionType() != null ? question.getQuestionType().name() : null);
            dto.setTopic(question.getTopic() != null && !question.getTopic().isBlank()
                    ? question.getTopic().trim()
                    : DEFAULT_TOPIC);
            dto.setTags(parseTags(question.getTags()));
            dto.setDifficulty(question.getDifficulty());
            dto.setAssessmentScope(seenInQuiz && seenInExam ? "MIXED" : (seenInExam ? "EXAM" : "QUIZ"));

            dto.setTotalAttempts(totalEvaluated);
            dto.setCorrectCount(correctCount);
            dto.setPartiallyCorrectCount(partialCount);
            dto.setIncorrectCount(incorrectCount);
            dto.setUnansweredCount(unansweredCount);
            dto.setMissedCount(missed);
            dto.setPendingGradingCount(pendingGradingCount);

            dto.setAccuracyPercentage(accuracy);
            dto.setWrongRatePercentage(wrongRate);
            dto.setAverageMarksPercentage(avgMarksPct);

            dto.setPossiblyAmbiguous(!ambiguityReasons.isEmpty());
            dto.setAmbiguityReasons(ambiguityReasons);
            dto.setReportedCount(reportedCount);

            dto.setQuestionLink("/api/instructor/questions/" + question.getId());
            dto.setQuestionVersionsLink("/api/instructor/questions/" + question.getId() + "/versions");
            dto.setCourseQuestionBankLink("/api/instructor/courses/" + courseId + "/questions");
            return dto;
        }
    }

    private static final class TopicAccumulator {
        private final String topic;
        private int questionCount;
        private long totalAttempts;
        private long correctCount;
        private long missedCount;
        private int ambiguousQuestionCount;
        private final List<MissedQuestionMetricDto> questions = new ArrayList<>();

        private TopicAccumulator(String topic) {
            this.topic = topic;
        }

        private void addQuestion(MissedQuestionMetricDto q) {
            this.questionCount++;
            this.totalAttempts += q.getTotalAttempts();
            this.correctCount += q.getCorrectCount();
            this.missedCount += q.getMissedCount();
            if (q.isPossiblyAmbiguous()) {
                this.ambiguousQuestionCount++;
            }
            this.questions.add(q);
        }

        private MissedTopicMetricDto toDto(Integer courseId, int maxQuestionLinks) {
            double accuracy = totalAttempts > 0 ? round1((correctCount * 100.0) / totalAttempts) : 0.0;
            double wrongRate = totalAttempts > 0 ? round1((missedCount * 100.0) / totalAttempts) : 0.0;

            List<Integer> topQuestionIds = questions.stream()
                    .sorted(Comparator
                            .comparingDouble(MissedQuestionMetricDto::getWrongRatePercentage).reversed()
                            .thenComparing(Comparator.comparingLong(MissedQuestionMetricDto::getMissedCount).reversed()))
                    .limit(Math.min(5, maxQuestionLinks))
                    .map(MissedQuestionMetricDto::getQuestionId)
                    .collect(Collectors.toList());

            MissedTopicMetricDto dto = new MissedTopicMetricDto();
            dto.setTopic(topic);
            dto.setQuestionCount(questionCount);
            dto.setTotalAttempts(totalAttempts);
            dto.setCorrectCount(correctCount);
            dto.setMissedCount(missedCount);
            dto.setAccuracyPercentage(accuracy);
            dto.setWrongRatePercentage(wrongRate);
            dto.setAmbiguousQuestionCount(ambiguousQuestionCount);
            dto.setSeverity(resolveSeverity(wrongRate));
            dto.setTopMissedQuestionIds(topQuestionIds);
            dto.setTopicQuestionBankLink("/api/instructor/questions/bank?courseId=" + courseId
                    + "&topic=" + URLEncoder.encode(topic, StandardCharsets.UTF_8));
            return dto;
        }
    }
}
