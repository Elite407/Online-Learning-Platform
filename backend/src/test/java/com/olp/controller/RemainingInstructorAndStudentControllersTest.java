package com.olp.controller;

import com.olp.dto.*;
import com.olp.dto.StudentPerformanceDtos.Overview;
import com.olp.entity.AssessmentType;
import com.olp.entity.ReportedQuestionStatus;
import com.olp.entity.User;
import com.olp.service.*;
import com.olp.service.InstructorPayoutStatementService.StatementPdfDownload;
import com.olp.service.InstructorPerformanceExportService.ExportDownloadPayload;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RemainingInstructorAndStudentControllersTest {

    @Mock private InstructorEnrollmentAnalyticsService analyticsService;
    @Mock private InstructorPayoutAccountService payoutAccountService;
    @Mock private InstructorPayoutStatementService statementService;
    @Mock private InstructorPerformanceExportService exportService;
    @Mock private InstructorRosterService rosterService;
    @Mock private StudentAiLearningService aiLearningService;
    @Mock private CourseCompletionService courseCompletionService;
    @Mock private CourseDiscussionService discussionService;
    @Mock private ExamActivityLogService examActivityLogService;
    @Mock private StudentPerformanceService studentPerformanceService;
    @Mock private StudentQuestionReportingService questionReportingService;
    @Mock private StudyScheduleService studyScheduleService;
    @Mock private StudentStudyScheduleService studentStudyScheduleService;

    private static User user(int id, String role) {
        User u = new User();
        u.setId(id);
        u.setRole(role);
        u.setName("User " + id);
        u.setEmail("u" + id + "@olp.test");
        return u;
    }

    @Test
    void instructorAnalyticsPayoutAndRosterControllers_DelegateAllEndpoints() {
        User inst = user(10, "instructor");
        User admin = user(1, "admin");
        Authentication instAuth = new TestingAuthenticationToken(inst, null);
        Authentication adminAuth = new TestingAuthenticationToken(admin, null);

        // InstructorAnalyticsController
        InstructorAnalyticsController analyticsCtrl = new InstructorAnalyticsController(analyticsService);
        when(analyticsService.resolveUser(instAuth)).thenReturn(inst);
        LocalDateTime now = LocalDateTime.now();
        EnrollmentAnalyticsResponse enrollResp = mock(EnrollmentAnalyticsResponse.class);
        when(analyticsService.getCourseEnrollmentAnalytics(5, "daily", 30, now, now, 30, inst)).thenReturn(enrollResp);
        assertSame(enrollResp, analyticsCtrl.getCourseEnrollmentAnalytics(5, "daily", 30, now, now, 30, instAuth).getBody());
        ActiveVsDroppedStats activeResp = mock(ActiveVsDroppedStats.class);
        when(analyticsService.getActiveVsDroppedStats(5, 30, inst)).thenReturn(activeResp);
        assertSame(activeResp, analyticsCtrl.getActiveVsDroppedStats(5, 30, instAuth).getBody());
        InstructorEnrollmentOverviewResponse overviewResp = mock(InstructorEnrollmentOverviewResponse.class);
        when(analyticsService.getInstructorOverview("weekly", 14, now, now, inst)).thenReturn(overviewResp);
        assertSame(overviewResp, analyticsCtrl.getInstructorOverview("weekly", 14, now, now, instAuth).getBody());

        // InstructorPayoutAccountController
        InstructorPayoutAccountController paCtrl = new InstructorPayoutAccountController(payoutAccountService);
        when(payoutAccountService.resolveUser(instAuth)).thenReturn(inst);
        when(payoutAccountService.resolveUser(adminAuth)).thenReturn(admin);
        PayoutAccountResponse paResp = mock(PayoutAccountResponse.class);
        when(payoutAccountService.getCurrentAccount(inst, 10)).thenReturn(paResp);
        assertSame(paResp, paCtrl.getPayoutAccount(10, instAuth).getBody());
        PayoutAccountUpsertRequest upsertReq = mock(PayoutAccountUpsertRequest.class);
        when(payoutAccountService.upsertPayoutAccount(inst, upsertReq)).thenReturn(paResp);
        assertSame(paResp, paCtrl.upsertPayoutAccount(upsertReq, instAuth).getBody());
        when(payoutAccountService.getAccountStatus(inst)).thenReturn(Map.of("verified", true));
        assertEquals(true, paCtrl.getPayoutAccountStatus(instAuth).getBody().get("verified"));
        when(payoutAccountService.listPendingVerifications(admin)).thenReturn(List.of(paResp));
        assertEquals(1, paCtrl.listPendingVerifications(adminAuth).getBody().size());
        PayoutAccountVerificationRequest verReq = mock(PayoutAccountVerificationRequest.class);
        when(payoutAccountService.verifyAccount(admin, 10, verReq)).thenReturn(paResp);
        assertSame(paResp, paCtrl.verifyPayoutAccount(10, verReq, adminAuth).getBody());

        // InstructorPayoutStatementController
        InstructorPayoutStatementController stmtCtrl = new InstructorPayoutStatementController(statementService);
        when(statementService.resolveUser(instAuth)).thenReturn(inst);
        when(statementService.listStatements(inst, 10, true, "MONTHLY", 0, 20)).thenReturn(Map.of("count", 1));
        assertEquals(1, stmtCtrl.listStatements(10, true, "MONTHLY", 0, 20, instAuth).getBody().get("count"));
        PayoutStatementResponse stmtResp = mock(PayoutStatementResponse.class);
        PayoutStatementGenerateRequest genReq = mock(PayoutStatementGenerateRequest.class);
        when(statementService.generateStatement(inst, genReq)).thenReturn(stmtResp);
        assertEquals(HttpStatus.CREATED, stmtCtrl.generateStatement(genReq, instAuth).getStatusCode());
        when(statementService.getStatement(inst, 77)).thenReturn(stmtResp);
        assertSame(stmtResp, stmtCtrl.getStatement(77, instAuth).getBody());
        when(statementService.getStatementVersions(inst, 77)).thenReturn(List.of(stmtResp));
        assertEquals(1, stmtCtrl.getStatementVersions(77, instAuth).getBody().size());
        PayoutStatementCorrectionRequest corrReq = mock(PayoutStatementCorrectionRequest.class);
        when(statementService.correctStatement(inst, 77, corrReq)).thenReturn(stmtResp);
        assertEquals(HttpStatus.CREATED, stmtCtrl.correctStatement(77, corrReq, instAuth).getStatusCode());
        byte[] pdfBytes = new byte[]{1, 2, 3};
        when(statementService.renderStatementPdf(inst, 77)).thenReturn(new StatementPdfDownload("s77.pdf", pdfBytes, "abc123"));
        ResponseEntity<byte[]> pdfRes = stmtCtrl.downloadStatementPdf(77, instAuth);
        assertEquals(MediaType.APPLICATION_PDF, pdfRes.getHeaders().getContentType());
        assertEquals("attachment; filename=\"s77.pdf\"", pdfRes.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION));
        assertEquals("abc123", pdfRes.getHeaders().getFirst("X-Statement-SHA256"));
        assertArrayEquals(pdfBytes, pdfRes.getBody());

        // InstructorRosterController
        InstructorRosterController rosterCtrl = new InstructorRosterController(rosterService);
        when(rosterService.resolveUser(instAuth)).thenReturn(inst);
        CourseRosterResponse rosterResp = mock(CourseRosterResponse.class);
        when(rosterService.getCourseRoster(5, "alice", 0, 10, "enrolledAt", "desc", inst)).thenReturn(rosterResp);
        assertSame(rosterResp, rosterCtrl.getCourseRoster(5, "alice", 0, 10, "enrolledAt", "desc", instAuth).getBody());
        assertSame(rosterResp, rosterCtrl.getCourseStudents(5, "alice", 0, 10, "enrolledAt", "desc", instAuth).getBody());
        CourseRosterSummaryResponse summaryResp = mock(CourseRosterSummaryResponse.class);
        when(rosterService.getRosterSummary(5, inst)).thenReturn(summaryResp);
        assertSame(summaryResp, rosterCtrl.getCourseRosterSummary(5, instAuth).getBody());
    }

    @Test
    void instructorPerformanceExportController_HandlesSyncAsyncAndDownloadHeaders() {
        User inst = user(10, "instructor");
        Authentication instAuth = new TestingAuthenticationToken(inst, null);
        InstructorPerformanceExportController ctrl = new InstructorPerformanceExportController(exportService);
        when(exportService.resolveUser(instAuth)).thenReturn(inst);

        PerformanceExportJobResponse asyncPending = new PerformanceExportJobResponse();
        asyncPending.setJobId("job-async");
        asyncPending.setExecutionMode("ASYNC");
        asyncPending.setStatus("PENDING");

        PerformanceExportJobResponse asyncCompleted = new PerformanceExportJobResponse();
        asyncCompleted.setJobId("job-done");
        asyncCompleted.setExecutionMode("ASYNC");
        asyncCompleted.setStatus("COMPLETED");

        PerformanceExportJobResponse syncPending = new PerformanceExportJobResponse();
        syncPending.setJobId("job-sync");
        syncPending.setExecutionMode("SYNC");
        syncPending.setStatus("PENDING");

        when(exportService.requestExport(eq(inst), eq(5), any()))
                .thenReturn(asyncPending, asyncCompleted, syncPending);

        assertEquals(HttpStatus.ACCEPTED, ctrl.createExportJob(5, null, instAuth).getStatusCode());
        assertEquals(HttpStatus.OK, ctrl.createExportJob(5, new PerformanceExportRequest(), instAuth).getStatusCode());
        assertEquals(HttpStatus.OK, ctrl.createExportJob(5, new PerformanceExportRequest(), instAuth).getStatusCode());

        ExportDownloadPayload queuedPayload = new ExportDownloadPayload(null, "application/json", null, asyncPending);
        byte[] csvBytes = "a,b\n1,2\n".getBytes();
        ExportDownloadPayload fileWithJob = new ExportDownloadPayload(csvBytes, "text/csv", "report.csv", asyncCompleted);
        ExportDownloadPayload fileWithoutJob = new ExportDownloadPayload(csvBytes, "text/csv", "report2.csv", null);

        when(exportService.executeOrQueueExport(eq(inst), eq(5), any(PerformanceExportRequest.class)))
                .thenReturn(queuedPayload, fileWithJob, fileWithoutJob);

        ResponseEntity<?> queuedRes = ctrl.directExportDownload(
                5, "CSV", "ALL", null, null, null, true, true, true, 10, false, instAuth);
        assertEquals(HttpStatus.ACCEPTED, queuedRes.getStatusCode());
        assertSame(asyncPending, queuedRes.getBody());

        ResponseEntity<?> fileRes1 = ctrl.directExportDownload(
                5, "CSV", "ALL", null, null, null, true, true, true, 10, false, instAuth);
        assertEquals(HttpStatus.OK, fileRes1.getStatusCode());
        assertEquals("job-done", fileRes1.getHeaders().getFirst("X-Export-Job-Id"));
        assertArrayEquals(csvBytes, (byte[]) fileRes1.getBody());

        ResponseEntity<?> fileRes2 = ctrl.directExportDownload(
                5, "CSV", "ALL", null, null, null, true, true, true, 10, false, instAuth);
        assertEquals(HttpStatus.OK, fileRes2.getStatusCode());
        assertNull(fileRes2.getHeaders().getFirst("X-Export-Job-Id"));

        when(exportService.getCourseExportLogs(inst, 5)).thenReturn(List.of(asyncCompleted));
        assertEquals(1, ctrl.listCourseExportLogs(5, instAuth).getBody().size());
        when(exportService.getExportJobStatus(inst, "job-done")).thenReturn(asyncCompleted);
        assertSame(asyncCompleted, ctrl.getExportJobStatus("job-done", instAuth).getBody());
        when(exportService.downloadExportJob(inst, "job-done")).thenReturn(fileWithJob);
        ResponseEntity<byte[]> dlRes = ctrl.downloadExportJob("job-done", instAuth);
        assertEquals("job-done", dlRes.getHeaders().getFirst("X-Export-Job-Id"));
        assertArrayEquals(csvBytes, dlRes.getBody());
    }

    @Test
    void studentAiCertificateDiscussionAndMonitoringControllers_AuthAndDelegation() {
        User stu = user(20, "student");
        Authentication stuAuth = new TestingAuthenticationToken(stu, null);
        Authentication badAuth = new TestingAuthenticationToken("principal-string", null);

        // StudentAiAssistantController
        StudentAiAssistantController aiCtrl = new StudentAiAssistantController(aiLearningService);
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ResponseStatusException.class,
                () -> aiCtrl.getWeakTopics(1, null)).getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ResponseStatusException.class,
                () -> aiCtrl.getWeakTopics(1, badAuth)).getStatusCode());
        AiAskRequest askReq = mock(AiAskRequest.class);
        AiAskResponse askResp = mock(AiAskResponse.class);
        when(aiLearningService.askAssistant(stu, askReq)).thenReturn(askResp);
        assertSame(askResp, aiCtrl.askAssistant(askReq, stuAuth).getBody());
        MultipartFile pdfFile = mock(MultipartFile.class);
        RagAskResponse ragResp = mock(RagAskResponse.class);
        when(aiLearningService.askAssistantWithPdf(stu, 5, "why?", 2, 3, pdfFile)).thenReturn(ragResp);
        assertSame(ragResp, aiCtrl.askAssistantWithPdf(5, "why?", 2, 3, pdfFile, stuAuth).getBody());
        AiSummaryRequest sumReq = mock(AiSummaryRequest.class);
        AiSummaryResponse sumResp = mock(AiSummaryResponse.class);
        when(aiLearningService.generateSummary(stu, sumReq)).thenReturn(sumResp);
        assertSame(sumResp, aiCtrl.generateSummary(sumReq, stuAuth).getBody());
        QuestionExplanationResponse expResp = mock(QuestionExplanationResponse.class);
        when(aiLearningService.getQuestionExplanation(stu, 9, 4)).thenReturn(expResp);
        assertSame(expResp, aiCtrl.getQuestionExplanation(9, 4, stuAuth).getBody());
        WeakTopicsResponse weakResp = mock(WeakTopicsResponse.class);
        when(aiLearningService.identifyWeakTopics(stu, 5)).thenReturn(weakResp);
        assertSame(weakResp, aiCtrl.getWeakTopics(5, stuAuth).getBody());
        ResourceRecommendationResponse recResp = mock(ResourceRecommendationResponse.class);
        when(aiLearningService.recommendLearningResources(stu, 5)).thenReturn(recResp);
        assertSame(recResp, aiCtrl.getRecommendations(5, stuAuth).getBody());

        // StudentCertificateController
        StudentCertificateController certCtrl = new StudentCertificateController(courseCompletionService);
        assertThrows(ResponseStatusException.class, () -> certCtrl.getMyCertificates(null));
        assertThrows(ResponseStatusException.class, () -> certCtrl.getMyCertificates(badAuth));
        CompletionEvaluationResult evalRes = mock(CompletionEvaluationResult.class);
        when(courseCompletionService.getStudentCompletionStatus(stu, 5)).thenReturn(evalRes);
        assertSame(evalRes, certCtrl.getCompletionStatus(5, stuAuth).getBody());
        CertificateResponse certResp = mock(CertificateResponse.class);
        when(courseCompletionService.issueCertificate(20, 5)).thenReturn(certResp);
        ResponseEntity<CertificateResponse> claimed = certCtrl.claimCertificate(5, stuAuth);
        assertEquals(HttpStatus.CREATED, claimed.getStatusCode());
        assertSame(certResp, claimed.getBody());
        when(courseCompletionService.getStudentCertificates(stu)).thenReturn(List.of(certResp));
        assertEquals(1, certCtrl.getMyCertificates(stuAuth).getBody().size());
        when(courseCompletionService.getStudentCertificate(stu, 99)).thenReturn(certResp);
        assertSame(certResp, certCtrl.getCertificateDetails(99, stuAuth).getBody());

        // StudentDiscussionController
        StudentDiscussionController discCtrl = new StudentDiscussionController(discussionService);
        assertThrows(ResponseStatusException.class, () -> discCtrl.getDiscussions(5, null, null));
        assertThrows(ResponseStatusException.class, () -> discCtrl.getDiscussions(5, null, badAuth));
        CourseDiscussionResponse discResp = mock(CourseDiscussionResponse.class);
        when(discussionService.getDiscussions(stu, 5, "Q")).thenReturn(List.of(discResp));
        assertEquals(1, discCtrl.getDiscussions(5, "Q", stuAuth).getBody().size());
        CourseDiscussionRequest discReq = mock(CourseDiscussionRequest.class);
        when(discussionService.createDiscussion(stu, 5, discReq)).thenReturn(discResp);
        assertEquals(HttpStatus.CREATED, discCtrl.createDiscussion(5, discReq, stuAuth).getStatusCode());
        when(discussionService.getDiscussionDetails(stu, 12)).thenReturn(Map.of("id", 12));
        assertEquals(12, discCtrl.getDiscussionDetails(12, stuAuth).getBody().get("id"));
        DiscussionReplyRequest replyReq = mock(DiscussionReplyRequest.class);
        DiscussionReplyResponse replyResp = mock(DiscussionReplyResponse.class);
        when(discussionService.replyToDiscussion(stu, 12, replyReq)).thenReturn(replyResp);
        assertEquals(HttpStatus.CREATED, discCtrl.replyToDiscussion(12, replyReq, stuAuth).getStatusCode());
        when(discussionService.upvoteDiscussion(stu, 12)).thenReturn(discResp);
        assertSame(discResp, discCtrl.upvoteDiscussion(12, stuAuth).getBody());

        // StudentExamMonitoringController
        StudentExamMonitoringController monCtrl = new StudentExamMonitoringController(examActivityLogService);
        assertThrows(ResponseStatusException.class, () -> monCtrl.getAttemptLogs(8, null));
        assertThrows(ResponseStatusException.class, () -> monCtrl.getAttemptLogs(8, badAuth));
        ExamMonitoringEventRequest evReq = mock(ExamMonitoringEventRequest.class);
        ExamMonitoringEventResponse evResp = mock(ExamMonitoringEventResponse.class);
        when(examActivityLogService.recordMonitoringEvent(stu, 8, evReq)).thenReturn(evResp);
        assertSame(evResp, monCtrl.recordEvent(8, evReq, stuAuth).getBody());
        ScreenShareConsentRequest ssReq = mock(ScreenShareConsentRequest.class);
        ResponseEntity<ApiResponse> ssRes = monCtrl.recordScreenShareConsent(8, ssReq, stuAuth);
        assertEquals("Screen sharing consent recorded successfully", ssRes.getBody().getMessage());
        verify(examActivityLogService).recordScreenShareConsent(stu, 8, ssReq);
        when(examActivityLogService.getAttemptLogs(stu, 8)).thenReturn(List.of());
        assertTrue(monCtrl.getAttemptLogs(8, stuAuth).getBody().isEmpty());
        when(examActivityLogService.getStudentAttemptQuestions(stu, 8)).thenReturn(List.of());
        assertTrue(monCtrl.getAttemptQuestions(8, stuAuth).getBody().isEmpty());
    }

    @Test
    void studentPerformanceReportingAndStudyControllers_DelegateAllEndpoints() {
        User stu = user(20, "student");
        Authentication stuAuth = new TestingAuthenticationToken(stu, null);
        Authentication badAuth = new TestingAuthenticationToken("bad", null);

        // StudentPerformanceController
        StudentPerformanceController perfCtrl = new StudentPerformanceController(studentPerformanceService);
        when(studentPerformanceService.resolveStudent(stuAuth)).thenReturn(stu);
        Overview ov = new Overview(1, 2, 90.0, 80.0, List.of());
        when(studentPerformanceService.overview(stu)).thenReturn(ov);
        assertSame(ov, perfCtrl.overview(stuAuth).getBody());
        when(studentPerformanceService.history(stu, 5)).thenReturn(List.of());
        assertTrue(perfCtrl.history(5, stuAuth).getBody().isEmpty());
        when(studentPerformanceService.topics(stu, 5)).thenReturn(List.of());
        assertTrue(perfCtrl.topics(5, stuAuth).getBody().isEmpty());
        when(studentPerformanceService.practiceTopics(stu, null)).thenReturn(List.of());
        assertTrue(perfCtrl.practiceTopics(null, stuAuth).getBody().isEmpty());
        when(studentPerformanceService.trend(stu, 5)).thenReturn(List.of());
        assertTrue(perfCtrl.trend(5, stuAuth).getBody().isEmpty());

        // StudentQuestionReportingController
        StudentQuestionReportingController qrCtrl = new StudentQuestionReportingController(questionReportingService);
        assertEquals(List.of("AMBIGUOUS", "INCORRECT", "INCOMPLETE", "OTHER"), qrCtrl.reasons());
        when(questionReportingService.currentStudent(stuAuth)).thenReturn(stu);
        StudentQuestionReportCreateRequest qrReq = new StudentQuestionReportCreateRequest(
                AssessmentType.QUIZ, 1, 2, "AMBIGUOUS", "Unclear wording", 3);
        StudentQuestionReportView qrView = new StudentQuestionReportView(
                9, 10, AssessmentType.QUIZ, 1, 2, 3, "AMBIGUOUS", "Unclear wording",
                LocalDateTime.now(), ReportedQuestionStatus.PENDING, null, null, null, false, null);
        when(questionReportingService.submit(stu, qrReq)).thenReturn(qrView);
        assertEquals(HttpStatus.CREATED, qrCtrl.submit(qrReq, stuAuth).getStatusCode());
        when(questionReportingService.history(stu)).thenReturn(List.of(qrView));
        assertEquals(1, qrCtrl.history(stuAuth).size());
        when(questionReportingService.status(stu, 3)).thenReturn(qrView);
        assertSame(qrView, qrCtrl.status(3, stuAuth));
        when(questionReportingService.resolutionFeed(stu)).thenReturn(List.of(qrView));
        assertEquals(1, qrCtrl.resolved(stuAuth).size());

        // StudentStudyScheduleController
        StudentStudyScheduleController schedCtrl = new StudentStudyScheduleController(studyScheduleService);
        assertThrows(ResponseStatusException.class, () -> schedCtrl.getSchedule(null, null, null));
        assertThrows(ResponseStatusException.class, () -> schedCtrl.getSchedule(null, null, badAuth));
        LocalDateTime t1 = LocalDateTime.now();
        when(studyScheduleService.getStudentSchedule(stu, t1, t1)).thenReturn(List.of());
        assertTrue(schedCtrl.getSchedule(t1, t1, stuAuth).getBody().isEmpty());
        StudyScheduleRequest ssReq = new StudyScheduleRequest();
        StudyScheduleResponse ssResp = new StudyScheduleResponse();
        when(studyScheduleService.createCustomItem(stu, ssReq)).thenReturn(ssResp);
        assertEquals(HttpStatus.CREATED, schedCtrl.createCustomItem(ssReq, stuAuth).getStatusCode());
        StudyScheduleGenerateRequest genReq = new StudyScheduleGenerateRequest();
        when(studyScheduleService.generatePersonalizedSchedule(stu, genReq)).thenReturn(List.of(ssResp));
        assertEquals(1, schedCtrl.generateSchedule(genReq, stuAuth).getBody().size());
        when(studyScheduleService.markItemCompleted(stu, 11, true)).thenReturn(ssResp);
        assertSame(ssResp, schedCtrl.markComplete(11, true, stuAuth).getBody());
        ResponseEntity<ApiResponse> delRes = schedCtrl.deleteItem(11, stuAuth);
        assertTrue(delRes.getBody().isSuccess());
        verify(studyScheduleService).deleteItem(stu, 11);

        // StudentStudySessionController
        StudentStudySessionController sessCtrl = new StudentStudySessionController(studentStudyScheduleService);
        OffsetDateTime from = OffsetDateTime.now().minusDays(1);
        OffsetDateTime to = OffsetDateTime.now().plusDays(1);
        when(studentStudyScheduleService.list(stuAuth, from, to)).thenReturn(List.of());
        assertTrue(sessCtrl.list(from, to, stuAuth).isEmpty());
        StudySessionRequest sesReq = new StudySessionRequest(5, "Study", "Notes", from, to);
        StudySessionResponse sesResp = new StudySessionResponse(4, 5, "Course", "Study", "Notes", from, to, false);
        when(studentStudyScheduleService.create(stuAuth, sesReq)).thenReturn(sesResp);
        assertEquals(HttpStatus.CREATED, sessCtrl.create(sesReq, stuAuth).getStatusCode());
        when(studentStudyScheduleService.update(stuAuth, 4, sesReq)).thenReturn(sesResp);
        assertSame(sesResp, sessCtrl.update(4, sesReq, stuAuth));
        when(studentStudyScheduleService.markCompleted(stuAuth, 4, true)).thenReturn(sesResp);
        assertSame(sesResp, sessCtrl.complete(4, true, stuAuth));
        ResponseEntity<Void> noContent = sessCtrl.delete(4, stuAuth);
        assertEquals(HttpStatus.NO_CONTENT, noContent.getStatusCode());
        verify(studentStudyScheduleService).delete(stuAuth, 4);
        when(studentStudyScheduleService.suggestions(stuAuth, 14)).thenReturn(List.of());
        assertTrue(sessCtrl.suggestions(14, stuAuth).isEmpty());
    }
}
