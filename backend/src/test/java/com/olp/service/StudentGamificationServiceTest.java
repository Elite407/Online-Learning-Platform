package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudentGamificationServiceTest {

    @Mock
    private StudentGamificationRepository gamificationRepository;

    @Mock
    private GamificationPointLogRepository pointLogRepository;

    @Mock
    private BadgeRepository badgeRepository;

    @Mock
    private StudentBadgeRepository studentBadgeRepository;

    @Mock
    private LearningChallengeRepository challengeRepository;

    @Mock
    private StudentChallengeProgressRepository challengeProgressRepository;

    @Mock
    private CourseGamificationRuleRepository courseRuleRepository;

    @Mock
    private StudentLeaderboardPreferenceRepository leaderboardPreferenceRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private CourseRepository courseRepository;

    @InjectMocks
    private StudentGamificationService gamificationService;

    private User student;
    private StudentGamification profile;

    @BeforeEach
    void setUp() {
        student = new User();
        student.setId(5);
        student.setName("Charlie");

        profile = new StudentGamification(student);
        profile.setId(1);
        profile.setTotalPoints(120);
        profile.setCurrentStreakDays(3);
        profile.setLongestStreakDays(5);
        profile.setLastActivityDate(LocalDate.now());
        profile.setLevel(2);
    }

    @Test
    void testGetGamificationProfile_Success() {
        when(gamificationRepository.findByStudentId(5)).thenReturn(Optional.of(profile));
        when(studentBadgeRepository.findByStudentId(5)).thenReturn(List.of());
        when(gamificationRepository.computeRankByPoints(120)).thenReturn(3);

        GamificationProfileResponse res = gamificationService.getProfile(student);

        assertNotNull(res);
        assertEquals(120, res.getTotalPoints());
        assertEquals(3, res.getCurrentStreakDays());
        assertEquals(2, res.getLevel());
        assertEquals(3, res.getRank());
    }

    @Test
    void testRecordActivity_AwardsPointsAndUpdatesProfile() {
        when(gamificationRepository.findByStudentId(5)).thenReturn(Optional.of(profile));
        when(gamificationRepository.save(any(StudentGamification.class))).thenAnswer(i -> i.getArgument(0));
        when(challengeRepository.findActiveChallenges(any(LocalDateTime.class))).thenReturn(List.of());

        GamificationProfileResponse res = gamificationService.recordActivity(student, "LECTURE_COMPLETED", 101, "Finished video lecture");

        assertNotNull(res);
        assertTrue(res.getTotalPoints() > 120);
        verify(pointLogRepository).save(any(GamificationPointLog.class));
        verify(gamificationRepository).save(profile);
    }

    @Test
    void testGetLeaderboard_Success() {
        when(gamificationRepository.findLeaderboard(any(Pageable.class))).thenReturn(List.of(profile));
        when(studentBadgeRepository.findByStudentId(5)).thenReturn(List.of());

        List<LeaderboardEntryDto> leaderboard = gamificationService.getLeaderboard(student, 10);

        assertNotNull(leaderboard);
        assertEquals(1, leaderboard.size());
        assertEquals("Charlie", leaderboard.get(0).getStudentName());
        assertEquals(1, leaderboard.get(0).getRank());
    }

    @Test
    void testGetChallenges_Success() {
        LearningChallenge challenge = new LearningChallenge();
        challenge.setId(10);
        challenge.setTitle("Quiz Sprinter");
        challenge.setDescription("Pass 3 quizzes");
        challenge.setPointsReward(50);
        challenge.setTargetType("QUIZ_PASS");
        challenge.setTargetCount(3);
        challenge.setStartDate(LocalDateTime.now().minusDays(1));
        challenge.setEndDate(LocalDateTime.now().plusDays(5));
        challenge.setIsActive(true);

        when(challengeRepository.findActiveChallenges(any(LocalDateTime.class))).thenReturn(List.of(challenge));
        when(challengeProgressRepository.findByStudentId(5)).thenReturn(List.of());

        List<LearningChallengeResponse> list = gamificationService.getActiveChallenges(student);

        assertNotNull(list);
        assertEquals(1, list.size());
        assertEquals("Quiz Sprinter", list.get(0).getTitle());
        assertEquals(0, list.get(0).getCurrentProgress());
        assertFalse(list.get(0).getIsCompleted());
    }

    @Test
    void testRecordActivity_StreaksMilestonesCustomBadgesAndChallenges() {
        assertThrows(InvalidCredentialsException.class,
                () -> gamificationService.recordActivity(null, "LECTURE_COMPLETED", 1, "desc", null));

        Course course = new Course(student, "Algo", "Desc", CourseStatus.PUBLISHED);
        course.setId(40);

        CourseGamificationRule disabledRule = new CourseGamificationRule();
        disabledRule.setCourse(course);
        disabledRule.setGamificationEnabled(false);
        when(courseRuleRepository.findByCourseId(40)).thenReturn(Optional.of(disabledRule));
        when(gamificationRepository.findByStudentId(5)).thenReturn(Optional.of(profile));
        when(gamificationRepository.computeRankByPoints(anyInt())).thenReturn(1);
        when(studentBadgeRepository.findByStudentId(5)).thenReturn(List.of());

        GamificationProfileResponse disabledResp = gamificationService.recordActivity(student, "LECTURE_COMPLETED", 1, "Skip", 40);
        assertEquals(120, disabledResp.getTotalPoints());

        // Active course rule with streak milestone, custom badge criteria, and challenges
        CourseGamificationRule rule = new CourseGamificationRule();
        rule.setCourse(course);
        rule.setGamificationEnabled(true);
        rule.setStreakEnabled(true);
        rule.setBadgesEnabled(true);
        rule.setChallengesEnabled(true);
        rule.setStreakMilestoneDays(4);
        rule.setStreakBonusPoints(50);
        rule.setQuizBadgeMinPasses(2);
        rule.setBadgeCriteriaJson(
                "[{\"badgeCode\":\"PTS_200\",\"metricType\":\"POINTS\",\"threshold\":200,\"enabled\":true},"
                        + "{\"badgeCode\":\"DISABLED_BADGE\",\"metricType\":\"STREAK_DAYS\",\"threshold\":1,\"enabled\":false},"
                        + "{\"badgeCode\":\"Q_BADGE\",\"metricType\":\"QUIZZES_PASSED\",\"threshold\":1,\"enabled\":true}]"
        );
        when(courseRuleRepository.findByCourseId(40)).thenReturn(Optional.of(rule));

        // Yesterday activity -> streak increments from 3 to 4 and hits milestone 4!
        profile.setLastActivityDate(LocalDate.now(ZoneOffset.UTC).minusDays(1));
        profile.setCurrentStreakDays(3);
        profile.setLongestStreakDays(3);

        Badge qMaster = new Badge("QUIZ_MASTER", "Quiz Master", "desc", "icon", 10, "QUIZ");
        Badge pts200 = new Badge("PTS_200", "200 Points", "desc", "icon", 20, "PTS");
        when(pointLogRepository.countByStudentAndActivityType(5, "QUIZ_PASSED")).thenReturn(2L);
        when(badgeRepository.findByCode(anyString())).thenAnswer(inv -> {
            String code = inv.getArgument(0);
            if ("QUIZ_MASTER".equals(code)) return Optional.of(qMaster);
            if ("PTS_200".equals(code)) return Optional.of(pts200);
            return Optional.empty();
        });

        LearningChallenge chPoints = new LearningChallenge(
                course, "Earn Points", "Desc", 40, "EARN_POINTS", 10,
                LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(2), true);
        chPoints.setId(501);

        LearningChallenge chQuiz = new LearningChallenge(
                null, "Pass Quizzes", "Desc", 15, "PASS_QUIZZES", 1,
                LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(2), true);
        chQuiz.setId(502);

        when(challengeRepository.findActiveChallengesByCourse(eq(40), any(LocalDateTime.class)))
                .thenReturn(List.of(chPoints, chQuiz));
        when(courseRuleRepository.findByCourseIdIn(Set.of(40))).thenReturn(List.of(rule));

        StudentChallengeProgress chQuizProg = new StudentChallengeProgress(student, chQuiz);
        chQuizProg.setCurrentProgress(0);
        when(challengeProgressRepository.findByStudentIdAndChallengeId(5, 501))
                .thenReturn(Optional.empty());
        when(challengeProgressRepository.findByStudentIdAndChallengeId(5, 502))
                .thenReturn(Optional.of(chQuizProg));

        GamificationProfileResponse updated = gamificationService.recordActivity(student, "QUIZ_PASSED", 9, "Quiz 1", 40);
        assertEquals(4, updated.getCurrentStreakDays());
        assertEquals(4, updated.getLongestStreakDays());
        assertTrue(updated.getTotalPoints() > 120);
        verify(pointLogRepository).save(argThat(l -> "STREAK_MILESTONE".equals(l.getActivityType())));
        verify(studentBadgeRepository, atLeastOnce()).save(any(StudentBadge.class));
        assertTrue(chQuizProg.getIsCompleted());
        assertNotNull(chQuizProg.getCompletedAt());
    }

    @Test
    void testBadgesLeaderboardAliasAndCourseSettings() {
        Badge b1 = new Badge("FIRST_ENROLLMENT", "Enrolled", "desc", "icon", 10, "BASIC");
        b1.setId(1);
        Badge b2 = new Badge("PERFECT_EXAM", "Exam Ace", "desc", "icon", 50, "EXAM");
        b2.setId(2);
        StudentBadge sb1 = new StudentBadge(student, b1);
        sb1.setAwardedAt(LocalDateTime.now());
        when(badgeRepository.findAll()).thenReturn(List.of(b1, b2));
        when(studentBadgeRepository.findByStudentId(5)).thenReturn(List.of(sb1));

        List<BadgeResponse> badges = gamificationService.getAllBadgesForStudent(student);
        assertEquals(2, badges.size());
        assertTrue(badges.stream().anyMatch(b -> "FIRST_ENROLLMENT".equals(b.getCode()) && Boolean.TRUE.equals(b.getIsEarned())));
        assertTrue(badges.stream().anyMatch(b -> "PERFECT_EXAM".equals(b.getCode()) && Boolean.FALSE.equals(b.getIsEarned())));

        // Global & Course Leaderboard + Alias Privacy
        Course course = new Course(student, "Algo", "Desc", CourseStatus.PUBLISHED);
        course.setId(40);
        CourseGamificationRule rule = new CourseGamificationRule();
        rule.setCourse(course);
        rule.setGamificationEnabled(true);
        rule.setLeaderboardEnabled(true);
        rule.setLeaderboardAliasAllowed(true);
        rule.setLeaderboardForceAlias(false);
        rule.setLeaderboardTopLimit(10);

        StudentLeaderboardPreference pref = new StudentLeaderboardPreference();
        pref.setStudent(student);
        pref.setCourse(course);
        pref.setUseAlias(true);
        pref.setAliasName("ShadowCoder");

        when(courseRuleRepository.findByCourseId(40)).thenReturn(Optional.of(rule));
        when(enrollmentRepository.findEnrolledStudentsByCourseId(40)).thenReturn(List.of(student));
        when(gamificationRepository.findLeaderboardByStudentIds(eq(List.of(5)), any(Pageable.class)))
                .thenReturn(List.of(profile));
        when(leaderboardPreferenceRepository.findForStudentsAndCourse(List.of(5), 40))
                .thenReturn(List.of(pref));
        when(leaderboardPreferenceRepository.findGlobalForStudents(List.of(5)))
                .thenReturn(List.of());

        Map<String, Object> meta = gamificationService.getCourseLeaderboardWithMeta(student, 40, 50);
        assertEquals(true, meta.get("leaderboardEnabled"));
        assertEquals(10, meta.get("leaderboardTopLimit"));
        @SuppressWarnings("unchecked")
        List<LeaderboardEntryDto> entries = (List<LeaderboardEntryDto>) meta.get("entries");
        assertEquals(1, entries.size());
        assertEquals("ShadowCoder", entries.get(0).getStudentName());
        assertTrue(entries.get(0).isAnonymousAlias());

        // Global leaderboard fallback
        when(gamificationRepository.findLeaderboard(PageRequest.of(0, 20))).thenReturn(List.of(profile));
        List<LeaderboardEntryDto> globalBoard = gamificationService.getLeaderboard(student, null);
        assertEquals("Charlie", globalBoard.get(0).getStudentName());

        // Course gamification settings + alias preferences update/validation
        when(leaderboardPreferenceRepository.findByStudentIdAndCourseId(5, 40)).thenReturn(Optional.of(pref));
        Map<String, Object> settings = gamificationService.getCourseGamificationSettingsForStudent(student, 40);
        assertEquals(40, settings.get("courseId"));
        assertTrue((Boolean) settings.get("gamificationEnabled"));

        LeaderboardAliasRequest badAlias = new LeaderboardAliasRequest();
        badAlias.setUseAlias(true);
        badAlias.setAliasName("!");
        assertThrows(IllegalArgumentException.class,
                () -> gamificationService.updateLeaderboardAliasPreference(student, badAlias));

        rule.setLeaderboardAliasAllowed(false);
        when(courseRepository.findById(40)).thenReturn(Optional.of(course));
        LeaderboardAliasRequest disallowedReq = new LeaderboardAliasRequest();
        disallowedReq.setCourseId(40);
        disallowedReq.setUseAlias(true);
        assertThrows(IllegalStateException.class,
                () -> gamificationService.updateLeaderboardAliasPreference(student, disallowedReq));

        rule.setLeaderboardAliasAllowed(true);
        LeaderboardAliasRequest blankAliasReq = new LeaderboardAliasRequest();
        blankAliasReq.setCourseId(40);
        blankAliasReq.setUseAlias(true);
        blankAliasReq.setAliasName("  ");
        when(leaderboardPreferenceRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        LeaderboardAliasResponse aliasResp = gamificationService.updateLeaderboardAliasPreference(student, blankAliasReq);
        assertTrue(aliasResp.isUseAlias());
        assertEquals("Learner #1005", aliasResp.getEffectiveDisplayName());
    }

    @Test
    void testNullGuardsAllActivityPointValuesLeaderboardToggleForceAliasAndChallengeTargets() {
        assertThrows(InvalidCredentialsException.class, () -> gamificationService.getProfile(null));
        assertThrows(InvalidCredentialsException.class, () -> gamificationService.getAllBadgesForStudent(null));
        assertThrows(InvalidCredentialsException.class, () -> gamificationService.getCourseLeaderboardWithMeta(null, 1, 10));
        assertThrows(InvalidCredentialsException.class, () -> gamificationService.getActiveChallenges(null, 1));
        assertThrows(InvalidCredentialsException.class, () -> gamificationService.getCourseGamificationSettingsForStudent(null, 1));
        assertThrows(InvalidCredentialsException.class, () -> gamificationService.getLeaderboardAliasPreference(null, 1));
        assertThrows(InvalidCredentialsException.class, () -> gamificationService.updateLeaderboardAliasPreference(null, null));
        assertThrows(IllegalArgumentException.class, () -> gamificationService.updateLeaderboardAliasPreference(student, null));

        // Broken streak (>1 day ago) resets streak to 1 + default activity points (EXAM_PASSED=50, COURSE_COMPLETED=150, etc.)
        StudentGamification lapsed = new StudentGamification(student);
        lapsed.setId(2);
        lapsed.setTotalPoints(50);
        lapsed.setCurrentStreakDays(9);
        lapsed.setLongestStreakDays(9);
        lapsed.setLastActivityDate(LocalDate.now(ZoneOffset.UTC).minusDays(3));

        when(gamificationRepository.findByStudentId(5)).thenReturn(Optional.of(lapsed));
        when(gamificationRepository.save(any(StudentGamification.class))).thenAnswer(inv -> inv.getArgument(0));
        when(gamificationRepository.computeRankByPoints(anyInt())).thenReturn(1);
        when(studentBadgeRepository.findByStudentId(5)).thenReturn(List.of());

        LearningChallenge streakCh = new LearningChallenge(
                null, "Streak 1", "Desc", 25, "STREAK_DAYS", 1,
                LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(1), true);
        streakCh.setId(601);
        when(challengeRepository.findActiveChallenges(any(LocalDateTime.class))).thenReturn(List.of(streakCh));
        when(challengeProgressRepository.findByStudentIdAndChallengeId(5, 601)).thenReturn(Optional.empty());

        GamificationProfileResponse examRes = gamificationService.recordActivity(student, "EXAM_PASSED", 11, "Final");
        assertEquals(1, examRes.getCurrentStreakDays()); // reset
        assertEquals(9, examRes.getLongestStreakDays()); // kept max
        // 50 base + 50 exam + 25 challenge completion = 125 -> level 2
        assertEquals(125, examRes.getTotalPoints());
        assertEquals(2, examRes.getLevel());

        // Course completion (+150), Discussion (+15), Assignment (+20), Unknown (+5)
        when(challengeRepository.findActiveChallenges(any(LocalDateTime.class))).thenReturn(List.of());
        gamificationService.recordActivity(student, "COURSE_COMPLETED", 1, "C");
        gamificationService.recordActivity(student, "DISCUSSION_POST", 1, "D");
        gamificationService.recordActivity(student, "ASSIGNMENT_SUBMITTED", 1, "A");
        GamificationProfileResponse unkRes = gamificationService.recordActivity(student, "UNKNOWN_ACT", 1, "U");
        assertEquals(125 + 150 + 15 + 20 + 5, unkRes.getTotalPoints());

        // ForceAlias & Disabled leaderboard + disabled course challenges
        Course course = new Course(student, "Systems", "Desc", CourseStatus.PUBLISHED);
        course.setId(77);
        CourseGamificationRule forceRule = new CourseGamificationRule();
        forceRule.setCourse(course);
        forceRule.setGamificationEnabled(true);
        forceRule.setLeaderboardEnabled(false);
        forceRule.setChallengesEnabled(false);
        forceRule.setLeaderboardForceAlias(true);
        when(courseRuleRepository.findByCourseId(77)).thenReturn(Optional.of(forceRule));

        assertTrue(gamificationService.getLeaderboard(student, 77, 10).isEmpty());
        assertTrue(gamificationService.getActiveChallenges(student, 77).isEmpty());
        @SuppressWarnings("unchecked")
        List<LeaderboardEntryDto> metaDisabledEntries =
                (List<LeaderboardEntryDto>) gamificationService.getCourseLeaderboardWithMeta(student, 77, 10).get("entries");
        assertTrue(metaDisabledEntries.isEmpty());

        forceRule.setLeaderboardEnabled(true);
        when(enrollmentRepository.findEnrolledStudentsByCourseId(77)).thenReturn(List.of(student));
        when(gamificationRepository.findLeaderboardByStudentIds(eq(List.of(5)), any(Pageable.class))).thenReturn(List.of(lapsed));
        when(leaderboardPreferenceRepository.findForStudentsAndCourse(List.of(5), 77)).thenReturn(List.of());
        List<LeaderboardEntryDto> forcedBoard = gamificationService.getLeaderboard(student, 77, 200);
        assertEquals(1, forcedBoard.size());
        assertTrue(forcedBoard.get(0).isAnonymousAlias());
        assertEquals("Learner #1005", forcedBoard.get(0).getStudentName());
    }
}
