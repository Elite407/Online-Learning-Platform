package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.repository.ReportedQuestionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminQuestionReportServiceTest {

    @Mock private ReportedQuestionRepository reportedQuestionRepository;
    @Mock private ReportedQuestionAlertService alertService;
    @Mock private ReportedQuestionReviewService reviewService;
    @Mock private QuestionCorrectionService correctionService;
    @Mock private AdminAuditService adminAuditService;
    @Mock private NotificationService notificationService;

    private AdminQuestionReportService service;
    private User admin;
    private User instructor;
    private ReportedQuestion reportedQuestion;

    @BeforeEach
    void setUp() {
        service = new AdminQuestionReportService(
                reportedQuestionRepository, alertService, reviewService,
                correctionService, adminAuditService, notificationService);
        admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);
        instructor = new User("Prof", "prof@olp.com", "hash", "instructor", "active");
        instructor.setId(2);
        Course course = new Course(instructor, "Algorithms", "Desc", CourseStatus.PUBLISHED);
        course.setId(10);

        reportedQuestion = new ReportedQuestion();
        reportedQuestion.setId(50);
        reportedQuestion.setQuestionId(99);
        reportedQuestion.setCourse(course);
        reportedQuestion.setStatus(ReportedQuestionStatus.ESCALATED);
    }

    @Test
    void getEscalatedReports_DefaultsToEscalatedStatus() {
        when(reviewService.getReportedQuestions(admin, null, null, null, ReportedQuestionStatus.ESCALATED))
                .thenReturn(List.of(new ReportedQuestionInboxResponse()));

        List<ReportedQuestionInboxResponse> res = service.getEscalatedReports(admin, null, null);
        assertEquals(1, res.size());
    }

    @Test
    void runSlaEscalationCheck_Success() {
        when(alertService.escalateUnresolvedReports()).thenReturn(3);

        Map<String, Object> res = service.runSlaEscalationCheck(admin);
        assertEquals(3, res.get("escalatedCount"));
        verify(adminAuditService).recordLog(eq(admin), eq("QUESTION_REPORT_SLA_CHECK"), eq("REPORTED_QUESTION"),
                eq("ALL"), anyString(), anyString(), isNull(), eq("3"), isNull());
    }

    @Test
    void overrideAndFinalize_WithRegrade_Success() {
        when(reportedQuestionRepository.findById(50)).thenReturn(Optional.of(reportedQuestion));
        ReportedQuestionDetailResponse detail = new ReportedQuestionDetailResponse();
        detail.setId(50);
        detail.setStatus(ReportedQuestionStatus.RESOLVED_CORRECTED);
        when(reviewService.reviewReportedQuestion(eq(admin), eq(50), any(ReportedQuestionReviewRequest.class)))
                .thenReturn(detail);

        ApplyQuestionCorrectionResponse corr = new ApplyQuestionCorrectionResponse();
        when(correctionService.applyCorrection(eq(admin), eq(50), any(ApplyQuestionCorrectionRequest.class)))
                .thenReturn(corr);

        AdminQuestionReportOverrideRequest req = new AdminQuestionReportOverrideRequest();
        req.setAction(ReportedQuestionReviewAction.CORRECT);
        req.setComment("Answer key B is correct");
        req.setApplyRegrade(true);
        req.setCorrectionPolicy(QuestionCorrectionPolicy.AWARD_FULL_MARKS);

        AdminQuestionReportOverrideResponse res = service.overrideAndFinalize(admin, 50, req);
        assertNotNull(res.getCorrectionResult());
        verify(correctionService).applyCorrection(eq(admin), eq(50), any(ApplyQuestionCorrectionRequest.class));
        verify(notificationService).notify(eq(instructor), eq("QUESTION_REPORT_ADMIN_OVERRIDE"), any(NotificationPayload.class));
    }
}
