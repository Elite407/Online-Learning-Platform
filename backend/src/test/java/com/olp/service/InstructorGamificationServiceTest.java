package com.olp.service;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InstructorGamificationServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseInstructorRepository courseInstructorRepository;
    @Mock private CourseGamificationRuleRepository ruleRepository;
    @Mock private GamificationAdminLimitRepository adminLimitRepository;
    @Mock private LearningChallengeRepository challengeRepository;
    @Mock private StudentChallengeProgressRepository challengeProgressRepository;
    @Mock private UserRepository userRepository;

    private InstructorGamificationService service;
    private User instructor;
    private User outsider;
    private User admin;
    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new InstructorGamificationService(
                courseRepository, courseInstructorRepository, ruleRepository, adminLimitRepository,
                challengeRepository, challengeProgressRepository, userRepository
        );
        instructor = new User("Ada", "ada@olp.test", "hash", "instructor");
        instructor.setId(5);
        outsider = new User("Other", "other@olp.test", "hash", "instructor");
        outsider.setId(6);
        admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(1);
        student = new User("Student", "s@olp.test", "hash", "student");
        student.setId(9);
        course = new Course(instructor, "Java Mastery", "Desc", (com.olp.entity.CourseStatus) null);
        course.setId(22);
    }

    @Test
    void resolveUserAndAdminLimits_validateRoleBoundsAndPersistence() {
        TestingAuthenticationToken unauth = new TestingAuthenticationToken("u", "p");
        unauth.setAuthenticated(false);
        assertThrows(AccessDeniedException.class, () -> service.resolveUser(null));
        assertThrows(AccessDeniedException.class, () -> service.resolveUser(unauth));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken(instructor, null, List.of())));
        when(userRepository.findByEmail("ada@olp.test")).thenReturn(Optional.of(instructor));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken("ada@olp.test", null, List.of())));

        when(adminLimitRepository.findAllOrderByIdDesc()).thenReturn(List.of());
        GamificationAdminLimitsDto defaults = service.getAdminLimits();
        assertEquals(50, defaults.getMaxPointsPerLecture());
        assertEquals(10, defaults.getMaxActiveChallengesPerCourse());

        assertThrows(AccessDeniedException.class, () -> service.updateAdminLimits(instructor, new GamificationAdminLimitsDto()));
        assertThrows(IllegalArgumentException.class, () -> service.updateAdminLimits(admin, null));

        GamificationAdminLimitsDto badStreak = new GamificationAdminLimitsDto();
        badStreak.setMinStreakDays(30);
        badStreak.setMaxStreakDays(10);
        assertThrows(IllegalArgumentException.class, () -> service.updateAdminLimits(admin, badStreak));

        GamificationAdminLimitsDto outOfRange = new GamificationAdminLimitsDto();
        outOfRange.setMaxPointsPerLecture(1001);
        assertThrows(IllegalArgumentException.class, () -> service.updateAdminLimits(admin, outOfRange));

        GamificationAdminLimitsDto valid = new GamificationAdminLimitsDto();
        valid.setMaxPointsPerLecture(75);
        valid.setMaxActiveChallengesPerCourse(15);
        when(adminLimitRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        GamificationAdminLimitsDto updated = service.updateAdminLimits(admin, valid);
        assertEquals(75, updated.getMaxPointsPerLecture());
        assertEquals(15, updated.getMaxActiveChallengesPerCourse());
        assertEquals("Admin", updated.getUpdatedByName());
    }

    @Test
    void courseRulesAndToggles_enforceOwnershipValidateAdminLimitsAndBadgeCriteria() {
        assertThrows(AccessDeniedException.class, () -> service.getCourseRules(student, 22));

        when(courseRepository.findById(22)).thenReturn(Optional.of(course));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(22, 6)).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> service.getCourseRules(outsider, 22));

        when(courseRepository.findById(999)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getCourseRules(instructor, 999));

        when(adminLimitRepository.findAllOrderByIdDesc()).thenReturn(List.of(GamificationAdminLimit.defaults()));
        when(ruleRepository.findByCourseId(22)).thenReturn(Optional.empty());

        CourseGamificationRulesResponse defaultResp = service.getCourseRules(instructor, 22);
        assertFalse(defaultResp.isCustomConfigured());
        assertEquals(22, defaultResp.getCourseId());
        assertNotNull(defaultResp.getAdminLimits());

        assertThrows(IllegalArgumentException.class, () -> service.upsertCourseRules(instructor, 22, null));

        CourseGamificationRulesRequest exceedsAdmin = new CourseGamificationRulesRequest();
        exceedsAdmin.setPointsLectureCompleted(999);
        assertThrows(IllegalArgumentException.class, () -> service.upsertCourseRules(instructor, 22, exceedsAdmin));

        CourseGamificationRulesRequest badBadgeCode = new CourseGamificationRulesRequest();
        badBadgeCode.setBadgeCriteria(List.of(new BadgeCriterionDto("bad code!", "POINTS", 100, true)));
        assertThrows(IllegalArgumentException.class, () -> service.upsertCourseRules(instructor, 22, badBadgeCode));

        CourseGamificationRulesRequest badBadgeMetric = new CourseGamificationRulesRequest();
        badBadgeMetric.setBadgeCriteria(List.of(new BadgeCriterionDto("GOLD", "UNKNOWN", 10, true)));
        assertThrows(IllegalArgumentException.class, () -> service.upsertCourseRules(instructor, 22, badBadgeMetric));

        CourseGamificationRulesRequest badStreakBadge = new CourseGamificationRulesRequest();
        badStreakBadge.setBadgeCriteria(List.of(new BadgeCriterionDto("STREAK_1", "STREAK_DAYS", 1, true)));
        assertThrows(IllegalArgumentException.class, () -> service.upsertCourseRules(instructor, 22, badStreakBadge));

        CourseGamificationRulesRequest validRules = new CourseGamificationRulesRequest();
        validRules.setGamificationEnabled(true);
        validRules.setStreakEnabled(true);
        validRules.setBadgesEnabled(true);
        validRules.setPointsLectureCompleted(20);
        validRules.setPointsQuizPassed(80);
        validRules.setStreakMilestoneDays(7);
        validRules.setStreakBonusPoints(50);
        validRules.setBadgeCriteria(List.of(
                new BadgeCriterionDto("starter", "POINTS", 500, true),
                new BadgeCriterionDto("STREAK_7", "STREAK_DAYS", 7, true)
        ));
        when(ruleRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        CourseGamificationRulesResponse saved = service.upsertCourseRules(instructor, 22, validRules);
        assertTrue(saved.isCustomConfigured());
        assertEquals(20, saved.getPointsLectureCompleted());
        assertEquals(2, saved.getBadgeCriteria().size());
        assertEquals("STARTER", saved.getBadgeCriteria().get(0).getBadgeCode());

        // Toggles: forceAlias sets aliasAllowed=true, topLimit validated [5,100]
        Map<String, Object> toggles = service.getCourseToggles(instructor, 22);
        assertEquals(22, toggles.get("courseId"));

        CourseGamificationTogglesRequest badTopLimit = new CourseGamificationTogglesRequest();
        badTopLimit.setLeaderboardTopLimit(3);
        assertThrows(IllegalArgumentException.class, () -> service.updateCourseToggles(instructor, 22, badTopLimit));

        CourseGamificationTogglesRequest forceAlias = new CourseGamificationTogglesRequest();
        forceAlias.setLeaderboardEnabled(true);
        forceAlias.setLeaderboardForceAlias(true);
        forceAlias.setLeaderboardAliasAllowed(false);
        forceAlias.setLeaderboardTopLimit(25);
        forceAlias.setChallengesEnabled(true);

        Map<String, Object> updatedToggles = service.updateCourseToggles(instructor, 22, forceAlias);
        assertEquals(true, updatedToggles.get("leaderboardForceAlias"));
        assertEquals(true, updatedToggles.get("leaderboardAliasAllowed"));
        assertEquals(25, updatedToggles.get("leaderboardTopLimit"));
    }

    @Test
    void courseChallengesCrud_validatesBoundsActiveLimitsOwnershipAndStats() {
        when(courseRepository.findById(22)).thenReturn(Optional.of(course));
        when(adminLimitRepository.findAllOrderByIdDesc()).thenReturn(List.of(GamificationAdminLimit.defaults()));

        CourseChallengeRequest badTitle = new CourseChallengeRequest();
        badTitle.setTitle("Ab");
        assertThrows(IllegalArgumentException.class, () -> service.createCourseChallenge(instructor, 22, badTitle));

        CourseChallengeRequest badDates = new CourseChallengeRequest();
        badDates.setTitle("Sprint Week");
        badDates.setTargetType("COMPLETE_LESSONS");
        badDates.setTargetCount(5);
        badDates.setPointsReward(100);
        badDates.setStartDate("2026-11-20");
        badDates.setEndDate("2026-11-10");
        assertThrows(IllegalArgumentException.class, () -> service.createCourseChallenge(instructor, 22, badDates));

        // Exceeding active challenge limit blocks creation
        CourseChallengeRequest valid = new CourseChallengeRequest();
        valid.setTitle("7-Day Sprint");
        valid.setDescription("Finish 5 quizzes");
        valid.setTargetType("pass_quizzes");
        valid.setTargetCount(5);
        valid.setPointsReward(200);
        valid.setStartDate("2026-01-01");
        valid.setEndDate("2027-01-01");
        valid.setIsActive(true);

        when(challengeRepository.countActiveByCourseId(22)).thenReturn(10L);
        assertThrows(IllegalStateException.class, () -> service.createCourseChallenge(instructor, 22, valid));

        when(challengeRepository.countActiveByCourseId(22)).thenReturn(1L);
        when(challengeRepository.save(any())).thenAnswer(inv -> {
            LearningChallenge c = inv.getArgument(0);
            c.setId(88);
            return c;
        });
        when(challengeProgressRepository.countProgressByChallengeIds(List.of(88)))
                .thenReturn(List.<Object[]>of(new Object[]{88, 12L, 4L}));

        CourseChallengeAdminResponse created = service.createCourseChallenge(instructor, 22, valid);
        assertEquals(88, created.getId());
        assertEquals("PASS_QUIZZES", created.getTargetType());
        assertEquals(12L, created.getParticipantsCount());
        assertEquals(4L, created.getCompletedCount());
        assertTrue(created.isActive());

        // Cross-course challenge lookup fails cleanly
        Course foreignCourse = new Course();
        foreignCourse.setId(99);
        LearningChallenge foreignChallenge = new LearningChallenge();
        foreignChallenge.setId(77);
        foreignChallenge.setCourse(foreignCourse);
        when(challengeRepository.findById(77)).thenReturn(Optional.of(foreignChallenge));
        assertThrows(IllegalArgumentException.class, () -> service.toggleCourseChallenge(instructor, 22, 77));

        LearningChallenge owned = new LearningChallenge(course, "Old", "Desc", 100, "PASS_QUIZZES", 3,
                LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(5), true);
        owned.setId(88);
        when(challengeRepository.findById(88)).thenReturn(Optional.of(owned));
        when(challengeRepository.findByCourseIdOrderByStartDateDesc(22)).thenReturn(List.of(owned));

        assertEquals(1, service.listCourseChallenges(admin, 22).size());

        valid.setTitle("Updated Sprint");
        valid.setPointsReward(300);
        CourseChallengeAdminResponse updated = service.updateCourseChallenge(instructor, 22, 88, valid);
        assertEquals("Updated Sprint", updated.getTitle());
        assertEquals(300, updated.getPointsReward());

        // Toggle active -> inactive -> active
        CourseChallengeAdminResponse deactivated = service.toggleCourseChallenge(instructor, 22, 88);
        assertFalse(deactivated.isActive());

        CourseChallengeAdminResponse reactivated = service.toggleCourseChallenge(instructor, 22, 88);
        assertTrue(reactivated.isActive());

        service.deleteCourseChallenge(instructor, 22, 88);
        verify(challengeRepository).delete(owned);
    }

    @Test
    void boundaryLimitsCoInstructorTogglesInactiveChallengeAndValidationErrors() {
        when(userRepository.findByEmail("none@olp.test")).thenReturn(Optional.empty());
        assertThrows(AccessDeniedException.class,
                () -> service.resolveUser(new UsernamePasswordAuthenticationToken("none@olp.test", null, List.of())));

        when(courseRepository.findById(22)).thenReturn(Optional.of(course));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(22, 6)).thenReturn(true);
        when(adminLimitRepository.findAllOrderByIdDesc()).thenReturn(List.of(GamificationAdminLimit.defaults()));

        // Co-instructor allowed + empty challenges list + malformed badgeCriteriaJson
        CourseGamificationRule badJsonRule = CourseGamificationRule.defaultsForCourse(course);
        badJsonRule.setBadgeCriteriaJson("{broken json");
        when(ruleRepository.findByCourseId(22)).thenReturn(Optional.of(badJsonRule));
        assertTrue(service.getCourseRules(outsider, 22).getBadgeCriteria().isEmpty());
        when(challengeRepository.findByCourseIdOrderByStartDateDesc(22)).thenReturn(List.of());
        assertTrue(service.listCourseChallenges(outsider, 22).isEmpty());

        // Badge criteria: 26 items > 25 fails; ACTIVITY > 500 fails; POINTS > max fails
        List<BadgeCriterionDto> tooMany = new java.util.ArrayList<>();
        for (int i = 0; i < 26; i++) {
            tooMany.add(new BadgeCriterionDto("B_" + i, "POINTS", 10, true));
        }
        CourseGamificationRulesRequest tooManyReq = new CourseGamificationRulesRequest();
        tooManyReq.setBadgeCriteria(tooMany);
        assertThrows(IllegalArgumentException.class, () -> service.upsertCourseRules(instructor, 22, tooManyReq));

        CourseGamificationRulesRequest tooHighPts = new CourseGamificationRulesRequest();
        tooHighPts.setBadgeCriteria(List.of(new BadgeCriterionDto("MEGA", "POINTS", 50001, true)));
        assertThrows(IllegalArgumentException.class, () -> service.upsertCourseRules(instructor, 22, tooHighPts));

        CourseGamificationRulesRequest tooHighAct = new CourseGamificationRulesRequest();
        tooHighAct.setBadgeCriteria(List.of(new BadgeCriterionDto("QUIZ_501", "QUIZZES_PASSED", 501, true)));
        assertThrows(IllegalArgumentException.class, () -> service.upsertCourseRules(instructor, 22, tooHighAct));

        // Toggles: null payload, topLimit=101 fails, boundaries 5 & 100 succeed, forceAlias=false keeps alias=false
        assertThrows(IllegalArgumentException.class, () -> service.updateCourseToggles(instructor, 22, null));
        CourseGamificationTogglesRequest top101 = new CourseGamificationTogglesRequest();
        top101.setLeaderboardTopLimit(101);
        assertThrows(IllegalArgumentException.class, () -> service.updateCourseToggles(instructor, 22, top101));

        when(ruleRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        CourseGamificationTogglesRequest minBoundary = new CourseGamificationTogglesRequest();
        minBoundary.setLeaderboardTopLimit(5);
        minBoundary.setLeaderboardForceAlias(false);
        minBoundary.setLeaderboardAliasAllowed(false);
        Map<String, Object> tMin = service.updateCourseToggles(instructor, 22, minBoundary);
        assertEquals(5, tMin.get("leaderboardTopLimit"));
        assertEquals(false, tMin.get("leaderboardAliasAllowed"));

        // Challenge edge cases: EARN_POINTS allows >500 goal, ISO datetime, inactive bypasses limit, toggle cap check
        assertThrows(IllegalArgumentException.class, () -> service.createCourseChallenge(instructor, 22, null));
        when(challengeRepository.findById(404)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.toggleCourseChallenge(instructor, 22, 404));

        CourseChallengeRequest badTarget = new CourseChallengeRequest();
        badTarget.setTitle("Earn Big");
        badTarget.setTargetType("UNKNOWN");
        badTarget.setTargetCount(1);
        badTarget.setStartDate("2026-01-01");
        badTarget.setEndDate("2026-02-01");
        assertThrows(IllegalArgumentException.class, () -> service.createCourseChallenge(instructor, 22, badTarget));

        CourseChallengeRequest badGoal = new CourseChallengeRequest();
        badGoal.setTitle("Bad Quiz Goal");
        badGoal.setTargetType("PASS_QUIZZES");
        badGoal.setTargetCount(501);
        badGoal.setStartDate("2026-01-01");
        badGoal.setEndDate("2026-02-01");
        assertThrows(IllegalArgumentException.class, () -> service.createCourseChallenge(instructor, 22, badGoal));

        CourseChallengeRequest badReward = new CourseChallengeRequest();
        badReward.setTitle("Bad Reward");
        badReward.setTargetType("EARN_POINTS");
        badReward.setTargetCount(1000);
        badReward.setPointsReward(-1);
        badReward.setStartDate("2026-01-01T00:00:00");
        badReward.setEndDate("2026-02-01T23:59:59");
        assertThrows(IllegalArgumentException.class, () -> service.createCourseChallenge(instructor, 22, badReward));

        CourseChallengeRequest badFormatDate = new CourseChallengeRequest();
        badFormatDate.setTitle("Bad Date Format");
        badFormatDate.setTargetType("EARN_POINTS");
        badFormatDate.setTargetCount(1000);
        badFormatDate.setPointsReward(100);
        badFormatDate.setStartDate("not-a-date");
        badFormatDate.setEndDate("2026-02-01");
        assertThrows(IllegalArgumentException.class, () -> service.createCourseChallenge(instructor, 22, badFormatDate));

        CourseChallengeRequest inactiveEarnPoints = new CourseChallengeRequest();
        inactiveEarnPoints.setTitle("Earn 1000");
        inactiveEarnPoints.setTargetType("EARN_POINTS");
        inactiveEarnPoints.setTargetCount(1000);
        inactiveEarnPoints.setPointsReward(0);
        inactiveEarnPoints.setStartDate("2026-01-01T00:00:00");
        inactiveEarnPoints.setEndDate("2026-02-01T23:59:59");
        inactiveEarnPoints.setIsActive(false);

        when(challengeRepository.save(any())).thenAnswer(inv -> {
            LearningChallenge c = inv.getArgument(0);
            c.setId(91);
            return c;
        });
        when(challengeProgressRepository.countProgressByChallengeIds(List.of(91))).thenReturn(List.of());
        CourseChallengeAdminResponse inactiveResp = service.createCourseChallenge(instructor, 22, inactiveEarnPoints);
        assertFalse(inactiveResp.isActive());
        assertFalse(inactiveResp.isCurrentlyRunning());

        LearningChallenge dormant = new LearningChallenge(course, "Dormant", null, 50, "EARN_POINTS", 100,
                LocalDateTime.now().minusDays(2), LocalDateTime.now().plusDays(2), false);
        dormant.setId(92);
        when(challengeRepository.findById(92)).thenReturn(Optional.of(dormant));
        when(challengeRepository.countActiveByCourseId(22)).thenReturn(10L);
        assertThrows(IllegalStateException.class, () -> service.toggleCourseChallenge(instructor, 22, 92));
        inactiveEarnPoints.setIsActive(true);
        assertThrows(IllegalStateException.class, () -> service.updateCourseChallenge(instructor, 22, 92, inactiveEarnPoints));
    }
}
