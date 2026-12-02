package com.olp.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olp.dto.BadgeCriterionDto;
import com.olp.dto.CourseChallengeAdminResponse;
import com.olp.dto.CourseChallengeRequest;
import com.olp.dto.CourseGamificationRulesRequest;
import com.olp.dto.CourseGamificationRulesResponse;
import com.olp.dto.CourseGamificationTogglesRequest;
import com.olp.dto.GamificationAdminLimitsDto;
import com.olp.entity.Course;
import com.olp.entity.CourseGamificationRule;
import com.olp.entity.GamificationAdminLimit;
import com.olp.entity.LearningChallenge;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseGamificationRuleRepository;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.GamificationAdminLimitRepository;
import com.olp.repository.LearningChallengeRepository;
import com.olp.repository.StudentChallengeProgressRepository;
import com.olp.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Step 65 / FR-I51 & Step 66 / FR-I52 — Instructor Gamification Rules, Admin Limits,
 * Leaderboard & Challenges Toggles, and Simple Per-Course Challenge Config Service.
 */
@Service
public class InstructorGamificationService {

    public static final Set<String> ALLOWED_BADGE_METRICS = Set.of(
            "POINTS", "STREAK_DAYS", "QUIZZES_PASSED", "EXAMS_PASSED", "LECTURES_COMPLETED"
    );

    public static final Set<String> ALLOWED_CHALLENGE_TARGETS = Set.of(
            "COMPLETE_LESSONS",
            "PASS_QUIZZES",
            "PASS_EXAMS",
            "SUBMIT_ASSIGNMENTS",
            "DISCUSSION_POSTS",
            "EARN_POINTS",
            "STREAK_DAYS"
    );

    private final CourseRepository courseRepository;
    private final CourseInstructorRepository courseInstructorRepository;
    private final CourseGamificationRuleRepository ruleRepository;
    private final GamificationAdminLimitRepository adminLimitRepository;
    private final LearningChallengeRepository challengeRepository;
    private final StudentChallengeProgressRepository challengeProgressRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    public InstructorGamificationService(
            CourseRepository courseRepository,
            CourseInstructorRepository courseInstructorRepository,
            CourseGamificationRuleRepository ruleRepository,
            GamificationAdminLimitRepository adminLimitRepository,
            LearningChallengeRepository challengeRepository,
            StudentChallengeProgressRepository challengeProgressRepository,
            UserRepository userRepository) {
        this.courseRepository = courseRepository;
        this.courseInstructorRepository = courseInstructorRepository;
        this.ruleRepository = ruleRepository;
        this.adminLimitRepository = adminLimitRepository;
        this.challengeRepository = challengeRepository;
        this.challengeProgressRepository = challengeProgressRepository;
        this.userRepository = userRepository;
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

    // =========================================================================
    // FR-I51: Admin Limits Management
    // =========================================================================

    @Transactional(readOnly = true)
    public GamificationAdminLimitsDto getAdminLimits() {
        return toLimitsDto(loadCurrentLimits());
    }

    @Transactional
    public GamificationAdminLimitsDto updateAdminLimits(User admin, GamificationAdminLimitsDto request) {
        requireAdmin(admin);
        if (request == null) {
            throw new IllegalArgumentException("Admin gamification limits payload is required.");
        }

        GamificationAdminLimit limits = loadCurrentLimits();
        if (limits.getId() == null) {
            limits = new GamificationAdminLimit();
        }

        int maxLecture = requireRange(request.getMaxPointsPerLecture(), limits.getMaxPointsPerLecture(), 0, 1000, "maxPointsPerLecture");
        int maxQuiz = requireRange(request.getMaxPointsPerQuiz(), limits.getMaxPointsPerQuiz(), 0, 2000, "maxPointsPerQuiz");
        int maxExam = requireRange(request.getMaxPointsPerExam(), limits.getMaxPointsPerExam(), 0, 5000, "maxPointsPerExam");
        int maxAssignment = requireRange(request.getMaxPointsPerAssignment(), limits.getMaxPointsPerAssignment(), 0, 2000, "maxPointsPerAssignment");
        int maxDiscussion = requireRange(request.getMaxPointsPerDiscussion(), limits.getMaxPointsPerDiscussion(), 0, 1000, "maxPointsPerDiscussion");
        int maxCourseComplete = requireRange(request.getMaxPointsPerCourseCompletion(), limits.getMaxPointsPerCourseCompletion(), 0, 10000, "maxPointsPerCourseCompletion");
        int maxDailyLogin = requireRange(request.getMaxPointsPerDailyLogin(), limits.getMaxPointsPerDailyLogin(), 0, 500, "maxPointsPerDailyLogin");
        int maxStreakBonus = requireRange(request.getMaxStreakBonusPoints(), limits.getMaxStreakBonusPoints(), 0, 2000, "maxStreakBonusPoints");
        int minStreak = requireRange(request.getMinStreakDays(), limits.getMinStreakDays(), 1, 365, "minStreakDays");
        int maxStreak = requireRange(request.getMaxStreakDays(), limits.getMaxStreakDays(), 1, 365, "maxStreakDays");
        if (maxStreak < minStreak) {
            throw new IllegalArgumentException("maxStreakDays must be greater than or equal to minStreakDays.");
        }
        int maxBadgePoints = requireRange(request.getMaxBadgePointsThreshold(), limits.getMaxBadgePointsThreshold(), 10, 100000, "maxBadgePointsThreshold");
        int maxChallengeReward = requireRange(request.getMaxChallengePointsReward(), limits.getMaxChallengePointsReward(), 0, 5000, "maxChallengePointsReward");
        int maxActiveChallenges = requireRange(request.getMaxActiveChallengesPerCourse(), limits.getMaxActiveChallengesPerCourse(), 1, 50, "maxActiveChallengesPerCourse");

        limits.setMaxPointsPerLecture(maxLecture);
        limits.setMaxPointsPerQuiz(maxQuiz);
        limits.setMaxPointsPerExam(maxExam);
        limits.setMaxPointsPerAssignment(maxAssignment);
        limits.setMaxPointsPerDiscussion(maxDiscussion);
        limits.setMaxPointsPerCourseCompletion(maxCourseComplete);
        limits.setMaxPointsPerDailyLogin(maxDailyLogin);
        limits.setMaxStreakBonusPoints(maxStreakBonus);
        limits.setMinStreakDays(minStreak);
        limits.setMaxStreakDays(maxStreak);
        limits.setMaxBadgePointsThreshold(maxBadgePoints);
        limits.setMaxChallengePointsReward(maxChallengeReward);
        limits.setMaxActiveChallengesPerCourse(maxActiveChallenges);
        limits.setUpdatedBy(admin);

        return toLimitsDto(adminLimitRepository.save(limits));
    }

    // =========================================================================
    // FR-I51: Per-Course Gamification Rules (Points, Badges, Streaks, Enable/Disable)
    // =========================================================================

    @Transactional(readOnly = true)
    public CourseGamificationRulesResponse getCourseRules(User actor, Integer courseId) {
        Course course = resolveAndAuthorizeCourse(actor, courseId);
        GamificationAdminLimit limits = loadCurrentLimits();
        Optional<CourseGamificationRule> existing = ruleRepository.findByCourseId(course.getId());
        CourseGamificationRule rule = existing.orElseGet(() -> CourseGamificationRule.defaultsForCourse(course));
        return toRulesResponse(rule, existing.isPresent(), limits);
    }

    @Transactional
    public CourseGamificationRulesResponse upsertCourseRules(
            User actor,
            Integer courseId,
            CourseGamificationRulesRequest request) {

        Course course = resolveAndAuthorizeCourse(actor, courseId);
        if (request == null) {
            throw new IllegalArgumentException("Gamification rules payload is required.");
        }

        GamificationAdminLimit limits = loadCurrentLimits();
        CourseGamificationRule rule = ruleRepository.findByCourseId(course.getId())
                .orElseGet(() -> CourseGamificationRule.defaultsForCourse(course));

        if (request.getGamificationEnabled() != null) {
            rule.setGamificationEnabled(request.getGamificationEnabled());
        }
        if (request.getStreakEnabled() != null) {
            rule.setStreakEnabled(request.getStreakEnabled());
        }
        if (request.getBadgesEnabled() != null) {
            rule.setBadgesEnabled(request.getBadgesEnabled());
        }

        // Validate points per activity within [0, admin limit]
        rule.setPointsLectureCompleted(validateWithinAdminLimit(
                request.getPointsLectureCompleted(), rule.getPointsLectureCompleted(), 0, limits.getMaxPointsPerLecture(), "pointsLectureCompleted"));
        rule.setPointsQuizPassed(validateWithinAdminLimit(
                request.getPointsQuizPassed(), rule.getPointsQuizPassed(), 0, limits.getMaxPointsPerQuiz(), "pointsQuizPassed"));
        rule.setPointsExamPassed(validateWithinAdminLimit(
                request.getPointsExamPassed(), rule.getPointsExamPassed(), 0, limits.getMaxPointsPerExam(), "pointsExamPassed"));
        rule.setPointsAssignmentSubmitted(validateWithinAdminLimit(
                request.getPointsAssignmentSubmitted(), rule.getPointsAssignmentSubmitted(), 0, limits.getMaxPointsPerAssignment(), "pointsAssignmentSubmitted"));
        rule.setPointsDiscussionPost(validateWithinAdminLimit(
                request.getPointsDiscussionPost(), rule.getPointsDiscussionPost(), 0, limits.getMaxPointsPerDiscussion(), "pointsDiscussionPost"));
        rule.setPointsCourseCompleted(validateWithinAdminLimit(
                request.getPointsCourseCompleted(), rule.getPointsCourseCompleted(), 0, limits.getMaxPointsPerCourseCompletion(), "pointsCourseCompleted"));
        rule.setPointsDailyLogin(validateWithinAdminLimit(
                request.getPointsDailyLogin(), rule.getPointsDailyLogin(), 0, limits.getMaxPointsPerDailyLogin(), "pointsDailyLogin"));

        // Validate streak milestone days & bonus points within admin bounds
        rule.setStreakMilestoneDays(validateWithinAdminLimit(
                request.getStreakMilestoneDays(), rule.getStreakMilestoneDays(), limits.getMinStreakDays(), limits.getMaxStreakDays(), "streakMilestoneDays"));
        rule.setStreakBonusPoints(validateWithinAdminLimit(
                request.getStreakBonusPoints(), rule.getStreakBonusPoints(), 0, limits.getMaxStreakBonusPoints(), "streakBonusPoints"));

        // Validate badge criteria
        rule.setQuizBadgeMinPasses(validateWithinAdminLimit(
                request.getQuizBadgeMinPasses(), rule.getQuizBadgeMinPasses(), 1, 100, "quizBadgeMinPasses"));
        rule.setBadgePointsThreshold(validateWithinAdminLimit(
                request.getBadgePointsThreshold(), rule.getBadgePointsThreshold(), 1, limits.getMaxBadgePointsThreshold(), "badgePointsThreshold"));

        if (request.getBadgeCriteria() != null) {
            List<BadgeCriterionDto> sanitized = validateAndNormalizeBadgeCriteria(request.getBadgeCriteria(), limits);
            rule.setBadgeCriteriaJson(serializeBadgeCriteria(sanitized));
        }

        rule.setUpdatedBy(actor);
        CourseGamificationRule saved = ruleRepository.save(rule);
        return toRulesResponse(saved, true, limits);
    }

    // =========================================================================
    // FR-I52: Per-Course Leaderboards & Challenges Toggles + Privacy Alias Controls
    // =========================================================================

    @Transactional(readOnly = true)
    public Map<String, Object> getCourseToggles(User actor, Integer courseId) {
        Course course = resolveAndAuthorizeCourse(actor, courseId);
        CourseGamificationRule rule = ruleRepository.findByCourseId(course.getId())
                .orElseGet(() -> CourseGamificationRule.defaultsForCourse(course));
        return buildTogglesMap(course, rule);
    }

    @Transactional
    public Map<String, Object> updateCourseToggles(
            User actor,
            Integer courseId,
            CourseGamificationTogglesRequest request) {

        Course course = resolveAndAuthorizeCourse(actor, courseId);
        if (request == null) {
            throw new IllegalArgumentException("Toggle configuration payload is required.");
        }

        CourseGamificationRule rule = ruleRepository.findByCourseId(course.getId())
                .orElseGet(() -> CourseGamificationRule.defaultsForCourse(course));

        if (request.getLeaderboardEnabled() != null) {
            rule.setLeaderboardEnabled(request.getLeaderboardEnabled());
        }
        if (request.getChallengesEnabled() != null) {
            rule.setChallengesEnabled(request.getChallengesEnabled());
        }
        if (request.getLeaderboardAliasAllowed() != null) {
            rule.setLeaderboardAliasAllowed(request.getLeaderboardAliasAllowed());
        }
        if (request.getLeaderboardForceAlias() != null) {
            rule.setLeaderboardForceAlias(request.getLeaderboardForceAlias());
            if (Boolean.TRUE.equals(request.getLeaderboardForceAlias())) {
                // Forcing aliases implies aliases are enabled
                rule.setLeaderboardAliasAllowed(Boolean.TRUE);
            }
        }
        if (request.getLeaderboardTopLimit() != null) {
            int limit = request.getLeaderboardTopLimit();
            if (limit < 5 || limit > 100) {
                throw new IllegalArgumentException("leaderboardTopLimit must be between 5 and 100.");
            }
            rule.setLeaderboardTopLimit(limit);
        }

        rule.setUpdatedBy(actor);
        CourseGamificationRule saved = ruleRepository.save(rule);
        return buildTogglesMap(course, saved);
    }

    // =========================================================================
    // FR-I52: Simple Per-Course Challenge Config (Name, Goal, Reward, Dates)
    // =========================================================================

    @Transactional(readOnly = true)
    public List<CourseChallengeAdminResponse> listCourseChallenges(User actor, Integer courseId) {
        Course course = resolveAndAuthorizeCourse(actor, courseId);
        List<LearningChallenge> challenges = challengeRepository.findByCourseIdOrderByStartDateDesc(course.getId());
        return mapChallengesWithStats(challenges);
    }

    @Transactional
    public CourseChallengeAdminResponse createCourseChallenge(
            User actor,
            Integer courseId,
            CourseChallengeRequest request) {

        Course course = resolveAndAuthorizeCourse(actor, courseId);
        GamificationAdminLimit limits = loadCurrentLimits();
        ValidatedChallenge validated = validateChallengeRequest(request, limits);

        if (validated.isActive()) {
            long currentActive = challengeRepository.countActiveByCourseId(course.getId());
            if (currentActive >= limits.getMaxActiveChallengesPerCourse()) {
                throw new IllegalStateException(
                        "Maximum active challenges per course reached (" + limits.getMaxActiveChallengesPerCourse() + ").");
            }
        }

        LearningChallenge challenge = new LearningChallenge(
                course,
                validated.title(),
                validated.description(),
                validated.pointsReward(),
                validated.targetType(),
                validated.targetCount(),
                validated.startDate(),
                validated.endDate(),
                validated.isActive()
        );
        LearningChallenge saved = challengeRepository.save(challenge);
        return mapChallengesWithStats(List.of(saved)).get(0);
    }

    @Transactional
    public CourseChallengeAdminResponse updateCourseChallenge(
            User actor,
            Integer courseId,
            Integer challengeId,
            CourseChallengeRequest request) {

        Course course = resolveAndAuthorizeCourse(actor, courseId);
        LearningChallenge challenge = requireChallengeInCourse(challengeId, course.getId());
        GamificationAdminLimit limits = loadCurrentLimits();
        ValidatedChallenge validated = validateChallengeRequest(request, limits);

        boolean becomingActive = !Boolean.TRUE.equals(challenge.getIsActive()) && validated.isActive();
        if (becomingActive) {
            long currentActive = challengeRepository.countActiveByCourseId(course.getId());
            if (currentActive >= limits.getMaxActiveChallengesPerCourse()) {
                throw new IllegalStateException(
                        "Maximum active challenges per course reached (" + limits.getMaxActiveChallengesPerCourse() + ").");
            }
        }

        challenge.setTitle(validated.title());
        challenge.setDescription(validated.description());
        challenge.setTargetType(validated.targetType());
        challenge.setTargetCount(validated.targetCount());
        challenge.setPointsReward(validated.pointsReward());
        challenge.setStartDate(validated.startDate());
        challenge.setEndDate(validated.endDate());
        challenge.setIsActive(validated.isActive());

        LearningChallenge saved = challengeRepository.save(challenge);
        return mapChallengesWithStats(List.of(saved)).get(0);
    }

    @Transactional
    public CourseChallengeAdminResponse toggleCourseChallenge(User actor, Integer courseId, Integer challengeId) {
        Course course = resolveAndAuthorizeCourse(actor, courseId);
        LearningChallenge challenge = requireChallengeInCourse(challengeId, course.getId());
        boolean nextState = !Boolean.TRUE.equals(challenge.getIsActive());

        if (nextState) {
            GamificationAdminLimit limits = loadCurrentLimits();
            long currentActive = challengeRepository.countActiveByCourseId(course.getId());
            if (currentActive >= limits.getMaxActiveChallengesPerCourse()) {
                throw new IllegalStateException(
                        "Maximum active challenges per course reached (" + limits.getMaxActiveChallengesPerCourse() + ").");
            }
        }

        challenge.setIsActive(nextState);
        LearningChallenge saved = challengeRepository.save(challenge);
        return mapChallengesWithStats(List.of(saved)).get(0);
    }

    @Transactional
    public void deleteCourseChallenge(User actor, Integer courseId, Integer challengeId) {
        Course course = resolveAndAuthorizeCourse(actor, courseId);
        LearningChallenge challenge = requireChallengeInCourse(challengeId, course.getId());
        challengeRepository.delete(challenge);
    }

    // =========================================================================
    // Validation & Mapping Helpers
    // =========================================================================

    private Course resolveAndAuthorizeCourse(User actor, Integer courseId) {
        if (actor == null || (!"instructor".equalsIgnoreCase(actor.getRole()) && !"admin".equalsIgnoreCase(actor.getRole()))) {
            throw new AccessDeniedException("Instructor or Administrator role required.");
        }
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + courseId));

        if ("admin".equalsIgnoreCase(actor.getRole())) {
            return course;
        }
        boolean isPrimaryOwner = course.getInstructor() != null
                && Objects.equals(course.getInstructor().getId(), actor.getId());
        boolean isCoInstructor = courseInstructorRepository.existsByCourseIdAndInstructorId(course.getId(), actor.getId());
        if (!isPrimaryOwner && !isCoInstructor) {
            throw new AccessDeniedException("You do not have permission to manage gamification settings for this course (DR-05).");
        }
        return course;
    }

    private LearningChallenge requireChallengeInCourse(Integer challengeId, Integer courseId) {
        LearningChallenge challenge = challengeRepository.findById(challengeId)
                .orElseThrow(() -> new ResourceNotFoundException("Learning challenge not found: " + challengeId));
        if (challenge.getCourse() == null || !Objects.equals(challenge.getCourse().getId(), courseId)) {
            throw new IllegalArgumentException("Challenge #" + challengeId + " does not belong to course #" + courseId + ".");
        }
        return challenge;
    }

    private void requireAdmin(User user) {
        if (user == null || !"admin".equalsIgnoreCase(user.getRole())) {
            throw new AccessDeniedException("Administrator privileges required.");
        }
    }

    private GamificationAdminLimit loadCurrentLimits() {
        List<GamificationAdminLimit> all = adminLimitRepository.findAllOrderByIdDesc();
        return all.isEmpty() ? GamificationAdminLimit.defaults() : all.get(0);
    }

    private int validateWithinAdminLimit(Integer requested, Integer existing, int min, int max, String fieldName) {
        int value = requested != null ? requested : (existing != null ? existing : min);
        if (value < min || value > max) {
            throw new IllegalArgumentException(
                    fieldName + " must be between " + min + " and " + max + " (within admin limits).");
        }
        return value;
    }

    private int requireRange(Integer requested, Integer fallback, int min, int max, String fieldName) {
        int value = requested != null ? requested : (fallback != null ? fallback : min);
        if (value < min || value > max) {
            throw new IllegalArgumentException(fieldName + " must be between " + min + " and " + max + ".");
        }
        return value;
    }

    private List<BadgeCriterionDto> validateAndNormalizeBadgeCriteria(
            List<BadgeCriterionDto> criteria,
            GamificationAdminLimit limits) {

        if (criteria.size() > 25) {
            throw new IllegalArgumentException("At most 25 custom badge criteria may be configured per course.");
        }
        List<BadgeCriterionDto> result = new ArrayList<>();
        for (BadgeCriterionDto item : criteria) {
            if (item == null) {
                continue;
            }
            String code = item.getBadgeCode() == null ? "" : item.getBadgeCode().trim().toUpperCase(Locale.ROOT);
            if (code.isEmpty() || !code.matches("^[A-Z0-9_]{2,50}$")) {
                throw new IllegalArgumentException("Invalid badgeCode: '" + item.getBadgeCode() + "'. Use 2-50 uppercase letters, digits, or underscores.");
            }
            String metric = item.getMetricType() == null ? "" : item.getMetricType().trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_BADGE_METRICS.contains(metric)) {
                throw new IllegalArgumentException("Invalid badge metricType: '" + item.getMetricType()
                        + "'. Allowed: " + String.join(", ", ALLOWED_BADGE_METRICS));
            }
            if (item.getThreshold() == null || item.getThreshold() < 1) {
                throw new IllegalArgumentException("Badge threshold for " + code + " must be at least 1.");
            }
            int threshold = item.getThreshold();
            if ("POINTS".equals(metric) && threshold > limits.getMaxBadgePointsThreshold()) {
                throw new IllegalArgumentException("Badge POINTS threshold for " + code
                        + " exceeds admin limit of " + limits.getMaxBadgePointsThreshold() + ".");
            }
            if ("STREAK_DAYS".equals(metric) && (threshold < limits.getMinStreakDays() || threshold > limits.getMaxStreakDays())) {
                throw new IllegalArgumentException("Badge STREAK_DAYS threshold for " + code
                        + " must be between " + limits.getMinStreakDays() + " and " + limits.getMaxStreakDays() + ".");
            }
            if (!"POINTS".equals(metric) && !"STREAK_DAYS".equals(metric) && threshold > 500) {
                throw new IllegalArgumentException("Badge activity threshold for " + code + " must be at most 500.");
            }
            result.add(new BadgeCriterionDto(code, metric, threshold, item.isEnabled()));
        }
        return result;
    }

    private ValidatedChallenge validateChallengeRequest(CourseChallengeRequest request, GamificationAdminLimit limits) {
        if (request == null) {
            throw new IllegalArgumentException("Challenge configuration payload is required.");
        }
        String title = request.getTitle() == null ? "" : request.getTitle().trim();
        if (title.length() < 3 || title.length() > 255) {
            throw new IllegalArgumentException("Challenge title must be between 3 and 255 characters.");
        }
        String description = request.getDescription() == null ? null : request.getDescription().trim();
        String targetType = request.getTargetType() == null ? "" : request.getTargetType().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_CHALLENGE_TARGETS.contains(targetType)) {
            throw new IllegalArgumentException("Invalid targetType. Allowed: " + String.join(", ", ALLOWED_CHALLENGE_TARGETS));
        }
        int targetCount = request.getTargetCount() == null ? 0 : request.getTargetCount();
        int maxGoal = "EARN_POINTS".equals(targetType) ? limits.getMaxBadgePointsThreshold() : 500;
        if (targetCount < 1 || targetCount > maxGoal) {
            throw new IllegalArgumentException("targetCount must be between 1 and " + maxGoal + ".");
        }
        int pointsReward = request.getPointsReward() == null ? 50 : request.getPointsReward();
        if (pointsReward < 0 || pointsReward > limits.getMaxChallengePointsReward()) {
            throw new IllegalArgumentException(
                    "pointsReward must be between 0 and " + limits.getMaxChallengePointsReward() + " (admin limit).");
        }
        if (request.getStartDate() == null || request.getStartDate().isBlank()
                || request.getEndDate() == null || request.getEndDate().isBlank()) {
            throw new IllegalArgumentException("Both startDate and endDate are required.");
        }
        LocalDateTime start = parseStartDateTime(request.getStartDate());
        LocalDateTime end = parseEndDateTime(request.getEndDate());
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("Challenge endDate must be after startDate.");
        }
        boolean active = request.getIsActive() == null || request.getIsActive();
        return new ValidatedChallenge(title, description, targetType, targetCount, pointsReward, start, end, active);
    }

    private List<CourseChallengeAdminResponse> mapChallengesWithStats(List<LearningChallenge> challenges) {
        if (challenges.isEmpty()) {
            return List.of();
        }
        List<Integer> ids = challenges.stream().map(LearningChallenge::getId).toList();
        Map<Integer, long[]> statsById = new HashMap<>();
        for (Object[] row : challengeProgressRepository.countProgressByChallengeIds(ids)) {
            Integer cid = ((Number) row[0]).intValue();
            long participants = row[1] == null ? 0L : ((Number) row[1]).longValue();
            long completed = row[2] == null ? 0L : ((Number) row[2]).longValue();
            statsById.put(cid, new long[]{participants, completed});
        }

        LocalDateTime now = LocalDateTime.now();
        List<CourseChallengeAdminResponse> responses = new ArrayList<>();
        for (LearningChallenge c : challenges) {
            CourseChallengeAdminResponse dto = new CourseChallengeAdminResponse();
            dto.setId(c.getId());
            if (c.getCourse() != null) {
                dto.setCourseId(c.getCourse().getId());
                dto.setCourseTitle(c.getCourse().getTitle());
            }
            dto.setTitle(c.getTitle());
            dto.setDescription(c.getDescription());
            dto.setTargetType(c.getTargetType());
            dto.setTargetCount(c.getTargetCount());
            dto.setPointsReward(c.getPointsReward());
            dto.setStartDate(c.getStartDate());
            dto.setEndDate(c.getEndDate());
            boolean active = Boolean.TRUE.equals(c.getIsActive());
            dto.setActive(active);
            dto.setCurrentlyRunning(active
                    && c.getStartDate() != null && !now.isBefore(c.getStartDate())
                    && c.getEndDate() != null && !now.isAfter(c.getEndDate()));
            long[] stats = statsById.getOrDefault(c.getId(), new long[]{0L, 0L});
            dto.setParticipantsCount(stats[0]);
            dto.setCompletedCount(stats[1]);
            dto.setCreatedAt(c.getCreatedAt());
            responses.add(dto);
        }
        return responses;
    }

    private Map<String, Object> buildTogglesMap(Course course, CourseGamificationRule rule) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("courseId", course.getId());
        map.put("courseTitle", course.getTitle());
        map.put("gamificationEnabled", Boolean.TRUE.equals(rule.getGamificationEnabled()));
        map.put("leaderboardEnabled", Boolean.TRUE.equals(rule.getLeaderboardEnabled()));
        map.put("challengesEnabled", Boolean.TRUE.equals(rule.getChallengesEnabled()));
        map.put("leaderboardAliasAllowed", Boolean.TRUE.equals(rule.getLeaderboardAliasAllowed()));
        map.put("leaderboardForceAlias", Boolean.TRUE.equals(rule.getLeaderboardForceAlias()));
        map.put("leaderboardTopLimit", rule.getLeaderboardTopLimit());
        map.put("updatedAt", rule.getUpdatedAt());
        return map;
    }

    private CourseGamificationRulesResponse toRulesResponse(
            CourseGamificationRule rule,
            boolean customConfigured,
            GamificationAdminLimit limits) {

        CourseGamificationRulesResponse dto = new CourseGamificationRulesResponse();
        if (rule.getCourse() != null) {
            dto.setCourseId(rule.getCourse().getId());
            dto.setCourseTitle(rule.getCourse().getTitle());
        }
        dto.setCustomConfigured(customConfigured);
        dto.setGamificationEnabled(Boolean.TRUE.equals(rule.getGamificationEnabled()));
        dto.setPointsLectureCompleted(rule.getPointsLectureCompleted());
        dto.setPointsQuizPassed(rule.getPointsQuizPassed());
        dto.setPointsExamPassed(rule.getPointsExamPassed());
        dto.setPointsAssignmentSubmitted(rule.getPointsAssignmentSubmitted());
        dto.setPointsDiscussionPost(rule.getPointsDiscussionPost());
        dto.setPointsCourseCompleted(rule.getPointsCourseCompleted());
        dto.setPointsDailyLogin(rule.getPointsDailyLogin());
        dto.setStreakEnabled(Boolean.TRUE.equals(rule.getStreakEnabled()));
        dto.setStreakMilestoneDays(rule.getStreakMilestoneDays());
        dto.setStreakBonusPoints(rule.getStreakBonusPoints());
        dto.setBadgesEnabled(Boolean.TRUE.equals(rule.getBadgesEnabled()));
        dto.setQuizBadgeMinPasses(rule.getQuizBadgeMinPasses());
        dto.setBadgePointsThreshold(rule.getBadgePointsThreshold());
        dto.setBadgeCriteria(deserializeBadgeCriteria(rule.getBadgeCriteriaJson()));
        dto.setLeaderboardEnabled(Boolean.TRUE.equals(rule.getLeaderboardEnabled()));
        dto.setChallengesEnabled(Boolean.TRUE.equals(rule.getChallengesEnabled()));
        dto.setLeaderboardAliasAllowed(Boolean.TRUE.equals(rule.getLeaderboardAliasAllowed()));
        dto.setLeaderboardForceAlias(Boolean.TRUE.equals(rule.getLeaderboardForceAlias()));
        dto.setLeaderboardTopLimit(rule.getLeaderboardTopLimit());
        dto.setAdminLimits(toLimitsDto(limits));
        if (rule.getUpdatedBy() != null) {
            dto.setUpdatedByName(rule.getUpdatedBy().getName());
        }
        dto.setUpdatedAt(rule.getUpdatedAt());
        return dto;
    }

    private GamificationAdminLimitsDto toLimitsDto(GamificationAdminLimit limits) {
        GamificationAdminLimitsDto dto = new GamificationAdminLimitsDto();
        dto.setMaxPointsPerLecture(limits.getMaxPointsPerLecture());
        dto.setMaxPointsPerQuiz(limits.getMaxPointsPerQuiz());
        dto.setMaxPointsPerExam(limits.getMaxPointsPerExam());
        dto.setMaxPointsPerAssignment(limits.getMaxPointsPerAssignment());
        dto.setMaxPointsPerDiscussion(limits.getMaxPointsPerDiscussion());
        dto.setMaxPointsPerCourseCompletion(limits.getMaxPointsPerCourseCompletion());
        dto.setMaxPointsPerDailyLogin(limits.getMaxPointsPerDailyLogin());
        dto.setMaxStreakBonusPoints(limits.getMaxStreakBonusPoints());
        dto.setMinStreakDays(limits.getMinStreakDays());
        dto.setMaxStreakDays(limits.getMaxStreakDays());
        dto.setMaxBadgePointsThreshold(limits.getMaxBadgePointsThreshold());
        dto.setMaxChallengePointsReward(limits.getMaxChallengePointsReward());
        dto.setMaxActiveChallengesPerCourse(limits.getMaxActiveChallengesPerCourse());
        if (limits.getUpdatedBy() != null) {
            dto.setUpdatedByName(limits.getUpdatedBy().getName());
        }
        dto.setUpdatedAt(limits.getUpdatedAt());
        return dto;
    }

    private String serializeBadgeCriteria(List<BadgeCriterionDto> criteria) {
        try {
            return objectMapper.writeValueAsString(criteria);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize badge criteria.", ex);
        }
    }

    private List<BadgeCriterionDto> deserializeBadgeCriteria(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<BadgeCriterionDto>>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private LocalDateTime parseStartDateTime(String raw) {
        try {
            String trimmed = raw.trim();
            return trimmed.contains("T") ? LocalDateTime.parse(trimmed) : LocalDate.parse(trimmed).atStartOfDay();
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Invalid startDate format. Use YYYY-MM-DD or ISO datetime.");
        }
    }

    private LocalDateTime parseEndDateTime(String raw) {
        try {
            String trimmed = raw.trim();
            return trimmed.contains("T")
                    ? LocalDateTime.parse(trimmed)
                    : LocalDate.parse(trimmed).atTime(LocalTime.of(23, 59, 59));
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Invalid endDate format. Use YYYY-MM-DD or ISO datetime.");
        }
    }

    private record ValidatedChallenge(
            String title,
            String description,
            String targetType,
            int targetCount,
            int pointsReward,
            LocalDateTime startDate,
            LocalDateTime endDate,
            boolean isActive) {}
}
