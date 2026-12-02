package com.olp.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Service managing student gamification, points awarding, learning streak tracking,
 * achievement badges, leaderboards, and learning challenges (FR-S66, FR-S67, FR-S68, FR-S69, FR-S70).
 * Reads per-course FR-I51 rules (points, badge criteria, streaks, enable/disable)
 * and enforces FR-I52 leaderboard/challenge toggles & privacy aliases.
 */
@Service
public class StudentGamificationService {

    private static final Pattern ALIAS_PATTERN = Pattern.compile("^[A-Za-z0-9 _.-]{2,40}$");

    private final StudentGamificationRepository gamificationRepository;
    private final GamificationPointLogRepository pointLogRepository;
    private final BadgeRepository badgeRepository;
    private final StudentBadgeRepository studentBadgeRepository;
    private final LearningChallengeRepository challengeRepository;
    private final StudentChallengeProgressRepository challengeProgressRepository;
    private final CourseGamificationRuleRepository courseRuleRepository;
    private final StudentLeaderboardPreferenceRepository leaderboardPreferenceRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final CourseRepository courseRepository;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    public StudentGamificationService(
            StudentGamificationRepository gamificationRepository,
            GamificationPointLogRepository pointLogRepository,
            BadgeRepository badgeRepository,
            StudentBadgeRepository studentBadgeRepository,
            LearningChallengeRepository challengeRepository,
            StudentChallengeProgressRepository challengeProgressRepository,
            CourseGamificationRuleRepository courseRuleRepository,
            StudentLeaderboardPreferenceRepository leaderboardPreferenceRepository,
            EnrollmentRepository enrollmentRepository,
            CourseRepository courseRepository) {
        this.gamificationRepository = gamificationRepository;
        this.pointLogRepository = pointLogRepository;
        this.badgeRepository = badgeRepository;
        this.studentBadgeRepository = studentBadgeRepository;
        this.challengeRepository = challengeRepository;
        this.challengeProgressRepository = challengeProgressRepository;
        this.courseRuleRepository = courseRuleRepository;
        this.leaderboardPreferenceRepository = leaderboardPreferenceRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.courseRepository = courseRepository;
    }

    @Transactional
    public StudentGamification getOrCreateGamification(User student) {
        return gamificationRepository.findByStudentId(student.getId())
                .orElseGet(() -> gamificationRepository.save(new StudentGamification(student)));
    }

    @Transactional(readOnly = true)
    public GamificationProfileResponse getProfile(User student) {
        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        StudentGamification gamification = gamificationRepository.findByStudentId(student.getId())
                .orElseGet(() -> new StudentGamification(student));

        List<StudentBadge> studentBadges = studentBadgeRepository.findByStudentId(student.getId());
        List<BadgeResponse> badgeDtos = studentBadges.stream()
                .map(sb -> BadgeResponse.fromEntity(sb.getBadge(), true, sb.getAwardedAt()))
                .collect(Collectors.toList());

        int rank = gamificationRepository.computeRankByPoints(gamification.getTotalPoints());

        GamificationProfileResponse response = new GamificationProfileResponse();
        response.setStudentId(student.getId());
        response.setStudentName(student.getName());
        response.setTotalPoints(gamification.getTotalPoints());
        response.setCurrentStreakDays(gamification.getCurrentStreakDays());
        response.setLongestStreakDays(gamification.getLongestStreakDays());
        response.setLastActivityDate(gamification.getLastActivityDate());
        response.setLevel(gamification.getLevel());
        response.setRank(rank);
        response.setTotalEarnedBadges(badgeDtos.size());
        response.setBadges(badgeDtos);

        return response;
    }

    @Transactional
    public GamificationProfileResponse recordActivity(User student, String activityType, Integer refId, String description) {
        return recordActivity(student, activityType, refId, description, null);
    }

    @Transactional
    public GamificationProfileResponse recordActivity(
            User student,
            String activityType,
            Integer refId,
            String description,
            Integer courseId) {

        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }

        // FR-I51: Read per-course gamification rules if a courseId is provided
        CourseGamificationRule courseRule = loadCourseRuleIfPresent(courseId);
        if (courseRule != null && !Boolean.TRUE.equals(courseRule.getGamificationEnabled())) {
            return getProfile(student);
        }

        StudentGamification gamification = getOrCreateGamification(student);

        int pointsToAdd = (courseRule != null)
                ? courseRule.getPointsForActivity(activityType)
                : computePoints(activityType);
        gamification.setTotalPoints(gamification.getTotalPoints() + pointsToAdd);

        // FR-S67 & FR-I51: Track student learning streaks (respecting course streak_enabled & milestone bonus)
        boolean streakEnabled = courseRule == null || Boolean.TRUE.equals(courseRule.getStreakEnabled());
        boolean streakIncrementedToday = false;
        if (streakEnabled) {
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            LocalDate lastDate = gamification.getLastActivityDate();

            if (lastDate == null) {
                gamification.setCurrentStreakDays(1);
                streakIncrementedToday = true;
            } else if (lastDate.plusDays(1).isEqual(today)) {
                gamification.setCurrentStreakDays(gamification.getCurrentStreakDays() + 1);
                streakIncrementedToday = true;
            } else if (lastDate.isBefore(today.minusDays(1))) {
                gamification.setCurrentStreakDays(1);
                streakIncrementedToday = true;
            }

            if (gamification.getCurrentStreakDays() > gamification.getLongestStreakDays()) {
                gamification.setLongestStreakDays(gamification.getCurrentStreakDays());
            }
            gamification.setLastActivityDate(today);

            // Award FR-I51 configurable streak milestone bonus points once when reaching the milestone
            if (streakIncrementedToday && courseRule != null) {
                int milestoneDays = courseRule.getStreakMilestoneDays() == null ? 7 : courseRule.getStreakMilestoneDays();
                int bonusPoints = courseRule.getStreakBonusPoints() == null ? 0 : courseRule.getStreakBonusPoints();
                if (milestoneDays > 0 && bonusPoints > 0 && gamification.getCurrentStreakDays() == milestoneDays) {
                    gamification.setTotalPoints(gamification.getTotalPoints() + bonusPoints);
                    pointLogRepository.save(new GamificationPointLog(
                            student,
                            "STREAK_MILESTONE",
                            bonusPoints,
                            courseId,
                            "Reached " + milestoneDays + "-day learning streak milestone"
                    ));
                }
            }
        }

        // Compute level (100 points per level)
        int newLevel = (gamification.getTotalPoints() / 100) + 1;
        gamification.setLevel(newLevel);

        gamificationRepository.save(gamification);

        // FR-S66: Award points and log entry
        GamificationPointLog log = new GamificationPointLog(
                student, activityType, pointsToAdd, refId, description
        );
        pointLogRepository.save(log);

        // FR-S68 & FR-I51: Award badges respecting course badge criteria & enable toggle
        if (courseRule == null || Boolean.TRUE.equals(courseRule.getBadgesEnabled())) {
            checkAndAwardBadges(student, gamification, activityType, courseRule);
        }

        // FR-S70 & FR-I52: Update active learning challenges respecting per-course challengesEnabled toggle
        if (courseRule == null || Boolean.TRUE.equals(courseRule.getChallengesEnabled())) {
            updateChallengeProgress(student, gamification, activityType, pointsToAdd, courseId);
        }

        return getProfile(student);
    }

    @Transactional(readOnly = true)
    public List<BadgeResponse> getAllBadgesForStudent(User student) {
        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        List<Badge> allBadges = badgeRepository.findAll();
        List<StudentBadge> earned = studentBadgeRepository.findByStudentId(student.getId());
        Map<Integer, LocalDateTime> earnedMap = earned.stream()
                .collect(Collectors.toMap(sb -> sb.getBadge().getId(), StudentBadge::getAwardedAt, (a, b) -> a));

        return allBadges.stream().map(b -> {
            boolean isEarned = earnedMap.containsKey(b.getId());
            LocalDateTime awardedAt = earnedMap.get(b.getId());
            return BadgeResponse.fromEntity(b, isEarned, awardedAt);
        }).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<LeaderboardEntryDto> getLeaderboard(User student, Integer limit) {
        return getLeaderboard(student, null, limit);
    }

    /**
     * FR-S69 & FR-I52: Returns global or course-scoped leaderboard respecting per-course
     * leaderboardEnabled toggle and student/course privacy alias rules.
     */
    @Transactional(readOnly = true)
    public List<LeaderboardEntryDto> getLeaderboard(User student, Integer courseId, Integer limit) {
        CourseGamificationRule courseRule = loadCourseRuleIfPresent(courseId);
        if (courseRule != null
                && (!Boolean.TRUE.equals(courseRule.getGamificationEnabled())
                || !Boolean.TRUE.equals(courseRule.getLeaderboardEnabled()))) {
            return List.of();
        }

        int courseTopCap = (courseRule != null && courseRule.getLeaderboardTopLimit() != null)
                ? courseRule.getLeaderboardTopLimit()
                : 100;
        int requested = (limit != null && limit > 0 && limit <= 100) ? limit : Math.min(20, courseTopCap);
        int max = Math.min(requested, courseTopCap);

        List<StudentGamification> list;
        if (courseId != null && enrollmentRepository != null) {
            List<User> enrolled = enrollmentRepository.findEnrolledStudentsByCourseId(courseId);
            if (enrolled.isEmpty()) {
                return List.of();
            }
            List<Integer> studentIds = enrolled.stream().map(User::getId).toList();
            list = gamificationRepository.findLeaderboardByStudentIds(studentIds, PageRequest.of(0, max));
        } else {
            list = gamificationRepository.findLeaderboard(PageRequest.of(0, max));
        }

        boolean aliasAllowed = courseRule == null || Boolean.TRUE.equals(courseRule.getLeaderboardAliasAllowed());
        boolean forceAlias = courseRule != null && Boolean.TRUE.equals(courseRule.getLeaderboardForceAlias());
        Map<Integer, StudentLeaderboardPreference> prefByStudent = loadLeaderboardPreferences(list, courseId);

        List<LeaderboardEntryDto> result = new ArrayList<>();
        int rank = 1;
        for (StudentGamification g : list) {
            Integer sid = g.getStudent().getId();
            int badgesCount = studentBadgeRepository.findByStudentId(sid).size();
            StudentLeaderboardPreference pref = prefByStudent.get(sid);

            boolean useAlias = forceAlias || (aliasAllowed && pref != null && Boolean.TRUE.equals(pref.getUseAlias()));
            String displayName;
            String aliasUsed = null;
            if (useAlias) {
                aliasUsed = (pref != null && pref.getAliasName() != null && !pref.getAliasName().isBlank())
                        ? pref.getAliasName()
                        : defaultPseudonym(sid);
                displayName = aliasUsed;
            } else {
                displayName = g.getStudent().getName();
            }

            LeaderboardEntryDto entry = new LeaderboardEntryDto(
                    rank++,
                    sid,
                    displayName,
                    g.getTotalPoints(),
                    g.getLevel(),
                    g.getCurrentStreakDays(),
                    badgesCount
            );
            entry.setAnonymousAlias(useAlias);
            entry.setDisplayAlias(aliasUsed);
            result.add(entry);
        }
        return result;
    }

    /**
     * FR-I52: Returns course-scoped leaderboard along with toggle & alias privacy metadata for the student UI.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getCourseLeaderboardWithMeta(User student, Integer courseId, Integer limit) {
        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        CourseGamificationRule rule = loadCourseRuleIfPresent(courseId);
        boolean gamificationEnabled = rule == null || Boolean.TRUE.equals(rule.getGamificationEnabled());
        boolean leaderboardEnabled = gamificationEnabled && (rule == null || Boolean.TRUE.equals(rule.getLeaderboardEnabled()));
        boolean aliasAllowed = rule == null || Boolean.TRUE.equals(rule.getLeaderboardAliasAllowed());
        boolean forceAlias = rule != null && Boolean.TRUE.equals(rule.getLeaderboardForceAlias());
        int topLimit = rule != null && rule.getLeaderboardTopLimit() != null ? rule.getLeaderboardTopLimit() : 20;

        List<LeaderboardEntryDto> entries = leaderboardEnabled
                ? getLeaderboard(student, courseId, limit)
                : List.of();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("courseId", courseId);
        response.put("gamificationEnabled", gamificationEnabled);
        response.put("leaderboardEnabled", leaderboardEnabled);
        response.put("leaderboardAliasAllowed", aliasAllowed);
        response.put("leaderboardForceAlias", forceAlias);
        response.put("leaderboardTopLimit", topLimit);
        response.put("entries", entries);
        return response;
    }

    @Transactional(readOnly = true)
    public List<LearningChallengeResponse> getActiveChallenges(User student) {
        return getActiveChallenges(student, null);
    }

    /**
     * FR-S70 & FR-I52: Returns active learning challenges filtered by per-course challengesEnabled toggle.
     */
    @Transactional(readOnly = true)
    public List<LearningChallengeResponse> getActiveChallenges(User student, Integer courseId) {
        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        if (courseId != null) {
            CourseGamificationRule rule = loadCourseRuleIfPresent(courseId);
            if (rule != null && (!Boolean.TRUE.equals(rule.getGamificationEnabled())
                    || !Boolean.TRUE.equals(rule.getChallengesEnabled()))) {
                return List.of();
            }
        }

        LocalDateTime now = LocalDateTime.now();
        List<LearningChallenge> activeChallenges = (courseId != null)
                ? challengeRepository.findActiveChallengesByCourse(courseId, now)
                : challengeRepository.findActiveChallenges(now);

        // Filter out challenges belonging to courses where challenges or gamification are disabled
        Set<Integer> disabledCourseIds = findDisabledChallengeCourseIds(activeChallenges);
        List<LearningChallenge> enabledChallenges = activeChallenges.stream()
                .filter(c -> c.getCourse() == null || !disabledCourseIds.contains(c.getCourse().getId()))
                .toList();

        List<StudentChallengeProgress> progressList = challengeProgressRepository.findByStudentId(student.getId());
        Map<Integer, StudentChallengeProgress> progressMap = progressList.stream()
                .collect(Collectors.toMap(p -> p.getChallenge().getId(), p -> p, (a, b) -> a));

        return enabledChallenges.stream().map(c -> {
            StudentChallengeProgress p = progressMap.get(c.getId());
            return LearningChallengeResponse.fromEntity(c, p);
        }).collect(Collectors.toList());
    }

    /**
     * FR-I51 & FR-I52: Lets the student UI read per-course toggles, point rules, and alias privacy settings.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getCourseGamificationSettingsForStudent(User student, Integer courseId) {
        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        CourseGamificationRule rule = loadCourseRuleIfPresent(courseId);
        if (rule == null) {
            rule = new CourseGamificationRule();
        }
        boolean masterEnabled = Boolean.TRUE.equals(rule.getGamificationEnabled());

        Map<String, Integer> pointsPerActivity = new LinkedHashMap<>();
        pointsPerActivity.put("LECTURE_COMPLETED", rule.getPointsLectureCompleted());
        pointsPerActivity.put("QUIZ_PASSED", rule.getPointsQuizPassed());
        pointsPerActivity.put("EXAM_PASSED", rule.getPointsExamPassed());
        pointsPerActivity.put("ASSIGNMENT_SUBMITTED", rule.getPointsAssignmentSubmitted());
        pointsPerActivity.put("DISCUSSION_POST", rule.getPointsDiscussionPost());
        pointsPerActivity.put("COURSE_COMPLETED", rule.getPointsCourseCompleted());
        pointsPerActivity.put("DAILY_LOGIN", rule.getPointsDailyLogin());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("courseId", courseId);
        result.put("gamificationEnabled", masterEnabled);
        result.put("streakEnabled", masterEnabled && Boolean.TRUE.equals(rule.getStreakEnabled()));
        result.put("badgesEnabled", masterEnabled && Boolean.TRUE.equals(rule.getBadgesEnabled()));
        result.put("leaderboardEnabled", masterEnabled && Boolean.TRUE.equals(rule.getLeaderboardEnabled()));
        result.put("challengesEnabled", masterEnabled && Boolean.TRUE.equals(rule.getChallengesEnabled()));
        result.put("leaderboardAliasAllowed", Boolean.TRUE.equals(rule.getLeaderboardAliasAllowed()));
        result.put("leaderboardForceAlias", Boolean.TRUE.equals(rule.getLeaderboardForceAlias()));
        result.put("leaderboardTopLimit", rule.getLeaderboardTopLimit());
        result.put("pointsPerActivity", pointsPerActivity);
        result.put("streakMilestoneDays", rule.getStreakMilestoneDays());
        result.put("streakBonusPoints", rule.getStreakBonusPoints());
        result.put("aliasPreference", getLeaderboardAliasPreference(student, courseId));
        return result;
    }

    /**
     * FR-I52: Reads the student's leaderboard privacy alias preference (course-specific or global default).
     */
    @Transactional(readOnly = true)
    public LeaderboardAliasResponse getLeaderboardAliasPreference(User student, Integer courseId) {
        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        CourseGamificationRule rule = loadCourseRuleIfPresent(courseId);
        boolean aliasAllowed = rule == null || Boolean.TRUE.equals(rule.getLeaderboardAliasAllowed());
        boolean forceAlias = rule != null && Boolean.TRUE.equals(rule.getLeaderboardForceAlias());

        StudentLeaderboardPreference pref = resolvePreferenceForStudent(student.getId(), courseId);
        boolean useAlias = forceAlias || (aliasAllowed && pref != null && Boolean.TRUE.equals(pref.getUseAlias()));
        String aliasName = pref != null ? pref.getAliasName() : null;
        String effectiveName = useAlias
                ? (aliasName != null && !aliasName.isBlank() ? aliasName : defaultPseudonym(student.getId()))
                : student.getName();

        LeaderboardAliasResponse dto = new LeaderboardAliasResponse();
        dto.setStudentId(student.getId());
        dto.setCourseId(courseId);
        dto.setUseAlias(useAlias);
        dto.setAliasName(aliasName);
        dto.setEffectiveDisplayName(effectiveName);
        dto.setAliasAllowedByCourse(aliasAllowed);
        dto.setForceAliasByCourse(forceAlias);
        if (pref != null) {
            dto.setUpdatedAt(pref.getUpdatedAt());
        }
        return dto;
    }

    /**
     * FR-I52: Updates the student's leaderboard privacy alias preference (global or per-course).
     */
    @Transactional
    public LeaderboardAliasResponse updateLeaderboardAliasPreference(User student, LeaderboardAliasRequest request) {
        if (student == null) {
            throw new InvalidCredentialsException("User is not authenticated");
        }
        if (request == null) {
            throw new IllegalArgumentException("Leaderboard alias preference payload is required.");
        }
        if (leaderboardPreferenceRepository == null) {
            throw new IllegalStateException("Leaderboard alias preferences are unavailable.");
        }

        Integer courseId = request.getCourseId();
        Course course = null;
        if (courseId != null) {
            course = courseRepository.findById(courseId)
                    .orElseThrow(() -> new ResourceNotFoundException("Course not found: " + courseId));
            CourseGamificationRule rule = loadCourseRuleIfPresent(courseId);
            if (rule != null && !Boolean.TRUE.equals(rule.getLeaderboardAliasAllowed()) && request.isUseAlias()) {
                throw new IllegalStateException("Leaderboard aliases are disabled for this course.");
            }
        }

        String cleanedAlias = request.getAliasName() == null ? null : request.getAliasName().trim();
        if (cleanedAlias != null && !cleanedAlias.isEmpty()) {
            if (!ALIAS_PATTERN.matcher(cleanedAlias).matches()) {
                throw new IllegalArgumentException(
                        "aliasName must be 2 to 40 characters using letters, numbers, spaces, dots, underscores, or hyphens.");
            }
        } else if (request.isUseAlias()) {
            cleanedAlias = defaultPseudonym(student.getId());
        } else {
            cleanedAlias = null;
        }

        Optional<StudentLeaderboardPreference> existing = (courseId != null)
                ? leaderboardPreferenceRepository.findByStudentIdAndCourseId(student.getId(), courseId)
                : leaderboardPreferenceRepository.findGlobalByStudentId(student.getId());

        StudentLeaderboardPreference pref = existing.orElseGet(StudentLeaderboardPreference::new);
        pref.setStudent(student);
        pref.setCourse(course);
        pref.setUseAlias(request.isUseAlias());
        pref.setAliasName(cleanedAlias);
        leaderboardPreferenceRepository.save(pref);

        return getLeaderboardAliasPreference(student, courseId);
    }

    // =========================================================================
    // Internal Rule & Challenge Evaluation Helpers
    // =========================================================================

    private int computePoints(String activityType) {
        if (activityType == null) return 5;
        return switch (activityType.toUpperCase().trim()) {
            case "LECTURE_COMPLETED" -> 10;
            case "QUIZ_PASSED" -> 25;
            case "EXAM_PASSED" -> 50;
            case "COURSE_COMPLETED" -> 150;
            case "DISCUSSION_POST" -> 15;
            case "ASSIGNMENT_SUBMITTED" -> 20;
            case "DAILY_LOGIN" -> 5;
            default -> 5;
        };
    }

    private void checkAndAwardBadges(
            User student,
            StudentGamification gamification,
            String activityType,
            CourseGamificationRule courseRule) {

        if (gamification.getCurrentStreakDays() >= 3) {
            awardBadgeIfNotPresent(student, "STREAK_3_DAYS");
        }
        int streakTarget = (courseRule != null && courseRule.getStreakMilestoneDays() != null)
                ? courseRule.getStreakMilestoneDays()
                : 7;
        if (gamification.getCurrentStreakDays() >= streakTarget) {
            awardBadgeIfNotPresent(student, "STREAK_7_DAYS");
        }
        if ("QUIZ_PASSED".equalsIgnoreCase(activityType)) {
            int minPasses = (courseRule != null && courseRule.getQuizBadgeMinPasses() != null)
                    ? courseRule.getQuizBadgeMinPasses()
                    : 1;
            if (minPasses <= 1 || pointLogRepository.countByStudentAndActivityType(student.getId(), "QUIZ_PASSED") >= minPasses) {
                awardBadgeIfNotPresent(student, "QUIZ_MASTER");
            }
        }
        if ("EXAM_PASSED".equalsIgnoreCase(activityType)) {
            awardBadgeIfNotPresent(student, "PERFECT_EXAM");
        }
        if ("COURSE_COMPLETED".equalsIgnoreCase(activityType)) {
            awardBadgeIfNotPresent(student, "COURSE_COMPLETED");
        }
        if ("DISCUSSION_POST".equalsIgnoreCase(activityType)) {
            awardBadgeIfNotPresent(student, "ACTIVE_COMMUNICATOR");
        }
        if ("FIRST_ENROLLMENT".equalsIgnoreCase(activityType)) {
            awardBadgeIfNotPresent(student, "FIRST_ENROLLMENT");
        }

        // FR-I51: Evaluate custom per-course badge criteria if configured
        if (courseRule != null && courseRule.getBadgeCriteriaJson() != null && !courseRule.getBadgeCriteriaJson().isBlank()) {
            for (BadgeCriterionDto criterion : parseBadgeCriteria(courseRule.getBadgeCriteriaJson())) {
                if (!criterion.isEnabled() || criterion.getBadgeCode() == null || criterion.getThreshold() == null) {
                    continue;
                }
                long currentMetric = resolveMetricValue(student.getId(), gamification, criterion.getMetricType());
                if (currentMetric >= criterion.getThreshold()) {
                    awardBadgeIfNotPresent(student, criterion.getBadgeCode());
                }
            }
        }
    }

    private long resolveMetricValue(Integer studentId, StudentGamification gamification, String metricType) {
        if (metricType == null) {
            return 0;
        }
        return switch (metricType.trim().toUpperCase(Locale.ROOT)) {
            case "POINTS" -> gamification.getTotalPoints();
            case "STREAK_DAYS" -> gamification.getCurrentStreakDays();
            case "QUIZZES_PASSED" -> pointLogRepository.countByStudentAndActivityType(studentId, "QUIZ_PASSED");
            case "EXAMS_PASSED" -> pointLogRepository.countByStudentAndActivityType(studentId, "EXAM_PASSED");
            case "LECTURES_COMPLETED" -> pointLogRepository.countByStudentAndActivityType(studentId, "LECTURE_COMPLETED");
            default -> 0;
        };
    }

    private void awardBadgeIfNotPresent(User student, String badgeCode) {
        if (!studentBadgeRepository.existsByStudentIdAndBadgeCode(student.getId(), badgeCode)) {
            badgeRepository.findByCode(badgeCode).ifPresent(badge -> {
                studentBadgeRepository.save(new StudentBadge(student, badge));
            });
        }
    }

    private void updateChallengeProgress(
            User student,
            StudentGamification gamification,
            String activityType,
            int pointsAwarded,
            Integer courseId) {

        LocalDateTime now = LocalDateTime.now();
        List<LearningChallenge> activeChallenges = (courseId != null)
                ? challengeRepository.findActiveChallengesByCourse(courseId, now)
                : challengeRepository.findActiveChallenges(now);

        Set<Integer> disabledCourseIds = findDisabledChallengeCourseIds(activeChallenges);

        for (LearningChallenge c : activeChallenges) {
            if (c.getCourse() != null && disabledCourseIds.contains(c.getCourse().getId())) {
                continue;
            }
            int increment = computeChallengeIncrement(c.getTargetType(), activityType, pointsAwarded, gamification);
            if (increment <= 0) {
                continue;
            }

            StudentChallengeProgress progress = challengeProgressRepository
                    .findByStudentIdAndChallengeId(student.getId(), c.getId())
                    .orElseGet(() -> new StudentChallengeProgress(student, c));

            if (!Boolean.TRUE.equals(progress.getIsCompleted())) {
                int updatedProgress = "STREAK_DAYS".equalsIgnoreCase(c.getTargetType())
                        ? Math.max(progress.getCurrentProgress(), gamification.getCurrentStreakDays())
                        : progress.getCurrentProgress() + increment;
                progress.setCurrentProgress(updatedProgress);
                if (progress.getCurrentProgress() >= c.getTargetCount()) {
                    progress.setIsCompleted(true);
                    progress.setCompletedAt(LocalDateTime.now());
                    StudentGamification g = getOrCreateGamification(student);
                    g.setTotalPoints(g.getTotalPoints() + c.getPointsReward());
                    gamificationRepository.save(g);
                }
                challengeProgressRepository.save(progress);
            }
        }
    }

    private int computeChallengeIncrement(
            String targetType,
            String activityType,
            int pointsAwarded,
            StudentGamification gamification) {

        if (targetType == null || activityType == null) {
            return 0;
        }
        String target = targetType.trim().toUpperCase(Locale.ROOT);
        String activity = activityType.trim().toUpperCase(Locale.ROOT);
        return switch (target) {
            case "COMPLETE_LESSONS" -> "LECTURE_COMPLETED".equals(activity) ? 1 : 0;
            case "PASS_QUIZZES", "QUIZ_PASS" -> "QUIZ_PASSED".equals(activity) ? 1 : 0;
            case "PASS_EXAMS" -> "EXAM_PASSED".equals(activity) ? 1 : 0;
            case "SUBMIT_ASSIGNMENTS" -> "ASSIGNMENT_SUBMITTED".equals(activity) ? 1 : 0;
            case "DISCUSSION_POSTS" -> "DISCUSSION_POST".equals(activity) ? 1 : 0;
            case "EARN_POINTS" -> Math.max(pointsAwarded, 0);
            case "STREAK_DAYS" -> gamification.getCurrentStreakDays();
            default -> 0;
        };
    }

    private CourseGamificationRule loadCourseRuleIfPresent(Integer courseId) {
        if (courseId == null || courseRuleRepository == null) {
            return null;
        }
        return courseRuleRepository.findByCourseId(courseId).orElse(null);
    }

    private Set<Integer> findDisabledChallengeCourseIds(List<LearningChallenge> challenges) {
        if (courseRuleRepository == null || challenges.isEmpty()) {
            return Set.of();
        }
        Set<Integer> courseIds = challenges.stream()
                .map(LearningChallenge::getCourse)
                .filter(Objects::nonNull)
                .map(Course::getId)
                .collect(Collectors.toSet());
        if (courseIds.isEmpty()) {
            return Set.of();
        }
        Set<Integer> disabled = new HashSet<>();
        for (CourseGamificationRule rule : courseRuleRepository.findByCourseIdIn(courseIds)) {
            if (!Boolean.TRUE.equals(rule.getGamificationEnabled())
                    || !Boolean.TRUE.equals(rule.getChallengesEnabled())) {
                disabled.add(rule.getCourse().getId());
            }
        }
        return disabled;
    }

    private Map<Integer, StudentLeaderboardPreference> loadLeaderboardPreferences(
            List<StudentGamification> rows,
            Integer courseId) {

        Map<Integer, StudentLeaderboardPreference> map = new HashMap<>();
        if (leaderboardPreferenceRepository == null || rows.isEmpty()) {
            return map;
        }
        List<Integer> studentIds = rows.stream()
                .map(g -> g.getStudent().getId())
                .distinct()
                .toList();

        List<StudentLeaderboardPreference> prefs = (courseId != null)
                ? leaderboardPreferenceRepository.findForStudentsAndCourse(studentIds, courseId)
                : leaderboardPreferenceRepository.findGlobalForStudents(studentIds);

        // Apply global first, then let course-specific override
        for (StudentLeaderboardPreference p : prefs) {
            if (p.getCourse() == null) {
                map.put(p.getStudent().getId(), p);
            }
        }
        for (StudentLeaderboardPreference p : prefs) {
            if (p.getCourse() != null) {
                map.put(p.getStudent().getId(), p);
            }
        }
        return map;
    }

    private StudentLeaderboardPreference resolvePreferenceForStudent(Integer studentId, Integer courseId) {
        if (leaderboardPreferenceRepository == null) {
            return null;
        }
        if (courseId != null) {
            Optional<StudentLeaderboardPreference> coursePref =
                    leaderboardPreferenceRepository.findByStudentIdAndCourseId(studentId, courseId);
            if (coursePref.isPresent()) {
                return coursePref.get();
            }
        }
        return leaderboardPreferenceRepository.findGlobalByStudentId(studentId).orElse(null);
    }

    private List<BadgeCriterionDto> parseBadgeCriteria(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<List<BadgeCriterionDto>>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static String defaultPseudonym(Integer studentId) {
        return "Learner #" + (1000 + (studentId == null ? 0 : studentId));
    }
}
