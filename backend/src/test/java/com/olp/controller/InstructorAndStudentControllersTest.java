package com.olp.controller;

import com.olp.dto.*;
import com.olp.dto.StudentExamDtos.*;
import com.olp.entity.User;
import com.olp.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InstructorAndStudentControllersTest {

    @Mock private InstructorEarningsSummaryService earningsService;
    @Mock private InstructorPayoutHistoryService payoutHistoryService;
    @Mock private InstructorPerformanceService performanceService;
    @Mock private InstructorMissedTopicsService missedTopicsService;
    @Mock private InstructorGamificationService instructorGamificationService;
    @Mock private StudentGamificationService studentGamificationService;
    @Mock private StudentNotificationService studentNotificationService;
    @Mock private CourseAnnouncementService announcementService;
    @Mock private StudentExamLifecycleService examLifecycleService;

    private final User instructor = new User("Ada", "ada@olp.test", "h", "instructor");
    private final User student = new User("Sam", "sam@olp.test", "h", "student");
    private final Authentication instAuth = new UsernamePasswordAuthenticationToken(instructor, null, List.of());
    private final Authentication stuAuth = new UsernamePasswordAuthenticationToken(student, null, List.of());

    @Test
    void instructorAnalyticsEarningsPayoutsAndGamificationControllers_delegateAllRoutes() {
        when(earningsService.resolveUser(instAuth)).thenReturn(instructor);
        InstructorEarningsSummaryController earnCtrl = new InstructorEarningsSummaryController(earningsService);
        EarningsSummaryResponse earnResp = new EarningsSummaryResponse();
        when(earningsService.getEarningsSummary(instructor, 10, "30D", null, null, "DAY")).thenReturn(earnResp);
        assertSame(earnResp, earnCtrl.getEarningsSummary(10, "30D", null, null, "DAY", instAuth).getBody());
        assertSame(earnResp, earnCtrl.getCourseEarningsSummary(10, "30D", null, null, "DAY", instAuth).getBody());
        when(earningsService.getEarningsTransactions(instructor, 10, "ALL", null, null, 0, 25))
                .thenReturn(Map.of("totalElements", 1));
        assertEquals(1, earnCtrl.getEarningsTransactions(10, "ALL", null, null, 0, 25, instAuth).getBody().get("totalElements"));

        when(payoutHistoryService.resolveUser(instAuth)).thenReturn(instructor);
        InstructorPayoutHistoryController phCtrl = new InstructorPayoutHistoryController(payoutHistoryService);
        PayoutHistoryResponse phResp = new PayoutHistoryResponse();
        PayoutStatusSummaryDto phSum = new PayoutStatusSummaryDto();
        PayoutDetailResponse phDet = new PayoutDetailResponse();
        when(payoutHistoryService.getPayoutHistory(instructor, null, "ALL", null, null, null, 0, 20)).thenReturn(phResp);
        assertSame(phResp, phCtrl.getPayoutHistory(null, "ALL", null, null, null, 0, 20, instAuth).getBody());
        when(payoutHistoryService.getPayoutStatusSummary(instructor, null)).thenReturn(phSum);
        assertSame(phSum, phCtrl.getPayoutSummary(null, instAuth).getBody());
        when(payoutHistoryService.getPayoutDetail(instructor, "REF-1")).thenReturn(phDet);
        assertSame(phDet, phCtrl.getPayoutDetail("REF-1", instAuth).getBody());

        when(performanceService.resolveUser(instAuth)).thenReturn(instructor);
        InstructorPerformanceController perfCtrl = new InstructorPerformanceController(performanceService);
        CourseAssessmentsOverviewResponse ov = new CourseAssessmentsOverviewResponse();
        when(performanceService.getCourseAssessmentsOverview(10, instructor)).thenReturn(ov);
        assertSame(ov, perfCtrl.getCourseAssessmentsOverview(10, instAuth).getBody());
        AssessmentPerformanceSummaryDto sum = new AssessmentPerformanceSummaryDto();
        when(performanceService.getAssessmentSummary(10, "QUIZ", 5, instructor)).thenReturn(sum);
        assertSame(sum, perfCtrl.getAssessmentSummary(10, "QUIZ", 5, instAuth).getBody());
        PageResponse<StudentAssessmentPerformanceDto> page = new PageResponse<>(List.of(), 0, 10, 0, 0, true);
        when(performanceService.getStudentsPerformanceForAssessment(10, "QUIZ", 5, null, 0, 10, instructor)).thenReturn(page);
        assertSame(page, perfCtrl.getStudentsPerformanceForAssessment(10, "QUIZ", 5, null, 0, 10, instAuth).getBody());
        StudentAssessmentPerformanceDto stuPerf = new StudentAssessmentPerformanceDto();
        when(performanceService.getStudentAttemptsForAssessment(10, "QUIZ", 5, 2, instructor)).thenReturn(stuPerf);
        assertSame(stuPerf, perfCtrl.getStudentAttemptsForAssessment(10, "QUIZ", 5, 2, instAuth).getBody());
        StudentCoursePerformanceReport stuRep = new StudentCoursePerformanceReport();
        when(performanceService.getStudentCoursePerformanceReport(10, 2, instructor)).thenReturn(stuRep);
        assertSame(stuRep, perfCtrl.getStudentCoursePerformanceReport(10, 2, instAuth).getBody());

        when(missedTopicsService.resolveUser(instAuth)).thenReturn(instructor);
        InstructorMissedTopicsController mtCtrl = new InstructorMissedTopicsController(missedTopicsService);
        MissedTopicsAnalyticsResponse mtResp = new MissedTopicsAnalyticsResponse();
        when(missedTopicsService.getMissedTopicsAnalytics(instructor, 10, 5, "ALL", null, null, null, false, null, null))
                .thenReturn(mtResp);
        assertSame(mtResp, mtCtrl.getMissedTopicsAnalytics(10, 5, "ALL", null, null, null, false, null, null, instAuth).getBody());
        when(missedTopicsService.getMissedQuestions(instructor, 10, 5, "ALL", null, null, null, false, true, null, null))
                .thenReturn(List.of());
        assertTrue(mtCtrl.getMissedQuestions(10, 5, "ALL", null, null, null, false, true, null, null, instAuth).getBody().isEmpty());
        MissedTopicsAiFeedDto feed = new MissedTopicsAiFeedDto();
        when(missedTopicsService.getMissedTopicsAiFeed(instructor, 10, 5, "ALL", null, null, null, false)).thenReturn(feed);
        assertSame(feed, mtCtrl.getMissedTopicsAiFeed(10, 5, "ALL", null, null, null, false, instAuth).getBody());

        when(instructorGamificationService.resolveUser(instAuth)).thenReturn(instructor);
        InstructorGamificationController igCtrl = new InstructorGamificationController(instructorGamificationService);
        GamificationAdminLimitsDto limits = new GamificationAdminLimitsDto();
        when(instructorGamificationService.getAdminLimits()).thenReturn(limits);
        assertSame(limits, igCtrl.getAdminLimits().getBody());
        when(instructorGamificationService.updateAdminLimits(instructor, limits)).thenReturn(limits);
        assertSame(limits, igCtrl.updateAdminLimits(limits, instAuth).getBody());
        CourseGamificationRulesResponse rules = new CourseGamificationRulesResponse();
        when(instructorGamificationService.getCourseRules(instructor, 10)).thenReturn(rules);
        assertSame(rules, igCtrl.getCourseRules(10, instAuth).getBody());
        CourseGamificationRulesRequest rReq = new CourseGamificationRulesRequest();
        when(instructorGamificationService.upsertCourseRules(instructor, 10, rReq)).thenReturn(rules);
        assertSame(rules, igCtrl.upsertCourseRules(10, rReq, instAuth).getBody());
        when(instructorGamificationService.getCourseToggles(instructor, 10)).thenReturn(Map.of("ok", true));
        assertEquals(true, igCtrl.getCourseToggles(10, instAuth).getBody().get("ok"));
        CourseGamificationTogglesRequest tReq = new CourseGamificationTogglesRequest();
        when(instructorGamificationService.updateCourseToggles(instructor, 10, tReq)).thenReturn(Map.of("toggled", true));
        assertEquals(true, igCtrl.updateCourseToggles(10, tReq, instAuth).getBody().get("toggled"));
        CourseChallengeAdminResponse chResp = new CourseChallengeAdminResponse();
        CourseChallengeRequest chReq = new CourseChallengeRequest();
        when(instructorGamificationService.listCourseChallenges(instructor, 10)).thenReturn(List.of(chResp));
        assertEquals(1, igCtrl.listCourseChallenges(10, instAuth).getBody().size());
        when(instructorGamificationService.createCourseChallenge(instructor, 10, chReq)).thenReturn(chResp);
        assertEquals(HttpStatus.CREATED, igCtrl.createCourseChallenge(10, chReq, instAuth).getStatusCode());
        when(instructorGamificationService.updateCourseChallenge(instructor, 10, 3, chReq)).thenReturn(chResp);
        assertSame(chResp, igCtrl.updateCourseChallenge(10, 3, chReq, instAuth).getBody());
        when(instructorGamificationService.toggleCourseChallenge(instructor, 10, 3)).thenReturn(chResp);
        assertSame(chResp, igCtrl.toggleCourseChallenge(10, 3, instAuth).getBody());
        assertEquals(true, igCtrl.deleteCourseChallenge(10, 3, instAuth).getBody().get("deleted"));
    }

    @Test
    void studentGamificationNotificationAnnouncementAndExamLifecycleControllers_enforceAuthAndDelegate() {
        StudentGamificationController sgCtrl = new StudentGamificationController(studentGamificationService);
        assertThrows(ResponseStatusException.class, () -> sgCtrl.getProfile(null));
        GamificationProfileResponse prof = new GamificationProfileResponse();
        when(studentGamificationService.getProfile(student)).thenReturn(prof);
        assertSame(prof, sgCtrl.getProfile(stuAuth).getBody());
        when(studentGamificationService.getAllBadgesForStudent(student)).thenReturn(List.of());
        assertTrue(sgCtrl.getBadges(stuAuth).getBody().isEmpty());
        when(studentGamificationService.getLeaderboard(student, 10, 20)).thenReturn(List.of());
        assertTrue(sgCtrl.getLeaderboard(10, 20, stuAuth).getBody().isEmpty());
        when(studentGamificationService.getCourseLeaderboardWithMeta(student, 10, 5)).thenReturn(Map.of("ok", true));
        assertEquals(true, sgCtrl.getCourseLeaderboard(10, 5, stuAuth).getBody().get("ok"));
        when(studentGamificationService.getCourseGamificationSettingsForStudent(student, 10)).thenReturn(Map.of("s", 1));
        assertEquals(1, sgCtrl.getCourseGamificationSettings(10, stuAuth).getBody().get("s"));
        LeaderboardAliasResponse aliasResp = new LeaderboardAliasResponse();
        LeaderboardAliasRequest aliasReq = new LeaderboardAliasRequest();
        when(studentGamificationService.getLeaderboardAliasPreference(student, 10)).thenReturn(aliasResp);
        assertSame(aliasResp, sgCtrl.getLeaderboardAlias(10, stuAuth).getBody());
        when(studentGamificationService.updateLeaderboardAliasPreference(student, aliasReq)).thenReturn(aliasResp);
        assertSame(aliasResp, sgCtrl.updateLeaderboardAlias(aliasReq, stuAuth).getBody());
        when(studentGamificationService.getActiveChallenges(student, 10)).thenReturn(List.of());
        assertTrue(sgCtrl.getChallenges(10, stuAuth).getBody().isEmpty());
        RecordActivityRequest actReq = new RecordActivityRequest("DAILY_LOGIN", 1, "Hi");
        actReq.setCourseId(10);
        when(studentGamificationService.recordActivity(student, "DAILY_LOGIN", 1, "Hi", 10)).thenReturn(prof);
        assertSame(prof, sgCtrl.recordActivity(actReq, stuAuth).getBody());

        StudentNotificationController snCtrl = new StudentNotificationController(studentNotificationService);
        assertThrows(ResponseStatusException.class, () -> snCtrl.getNotifications(false, null));
        when(studentNotificationService.getStudentNotifications(student, true)).thenReturn(List.of());
        assertTrue(snCtrl.getNotifications(true, stuAuth).getBody().isEmpty());
        when(studentNotificationService.getUnreadCount(student)).thenReturn(4L);
        assertEquals(4L, snCtrl.getUnreadCount(stuAuth).getBody().get("unreadCount"));
        StudentNotificationResponse snResp = new StudentNotificationResponse();
        when(studentNotificationService.markAsRead(student, 9)).thenReturn(snResp);
        assertSame(snResp, snCtrl.markAsRead(9, stuAuth).getBody());
        when(studentNotificationService.markAllAsRead(student)).thenReturn(3);
        assertTrue(snCtrl.markAllAsRead(stuAuth).getBody().getMessage().contains("3"));

        StudentAnnouncementController saCtrl = new StudentAnnouncementController(announcementService);
        assertThrows(ResponseStatusException.class, () -> saCtrl.getCourseAnnouncements(10, null));
        when(announcementService.getCourseAnnouncements(student, 10)).thenReturn(List.of());
        assertTrue(saCtrl.getCourseAnnouncements(10, stuAuth).getBody().isEmpty());
        CourseAnnouncementResponse annResp = new CourseAnnouncementResponse();
        when(announcementService.getAnnouncementById(student, 5)).thenReturn(annResp);
        assertSame(annResp, saCtrl.getAnnouncement(5, stuAuth).getBody());
        CourseAnnouncementRequest annReq = new CourseAnnouncementRequest();
        when(announcementService.createAnnouncement(instructor, 10, annReq)).thenReturn(annResp);
        assertEquals(HttpStatus.CREATED, saCtrl.createAnnouncement(10, annReq, instAuth).getStatusCode());

        StudentExamLifecycleController seCtrl = new StudentExamLifecycleController(examLifecycleService);
        assertThrows(ResponseStatusException.class, () -> seCtrl.list(null, null));
        when(examLifecycleService.list(student, "UPCOMING")).thenReturn(List.of());
        assertTrue(seCtrl.list("UPCOMING", stuAuth).isEmpty());
        ExamEligibilityResponse elig = new ExamEligibilityResponse();
        when(examLifecycleService.eligibility(student, 3)).thenReturn(elig);
        assertSame(elig, seCtrl.eligibility(3, stuAuth));
        ExamStartResponse startResp = new ExamStartResponse();
        when(examLifecycleService.start(student, 3)).thenReturn(startResp);
        assertSame(startResp, seCtrl.start(3, stuAuth));
    }
}
