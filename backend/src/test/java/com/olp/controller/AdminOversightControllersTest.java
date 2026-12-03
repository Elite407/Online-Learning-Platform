package com.olp.controller;

import com.olp.dto.*;
import com.olp.dto.PaymentSimulationDtos.PaymentPolicyUpdateRequest;
import com.olp.dto.PaymentSimulationDtos.RefundQueueResponse;
import com.olp.entity.ExamAttemptReviewStatus;
import com.olp.entity.ReportedQuestionStatus;
import com.olp.entity.User;
import com.olp.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminOversightControllersTest {

    @Mock private AdminCommunicationService communicationService;
    @Mock private AdminExamService examService;
    @Mock private AdminFinanceService financeService;
    @Mock private AdminModerationService moderationService;
    @Mock private AdminPlatformConfigService configService;
    @Mock private AdminQuestionReportService questionReportService;
    @Mock private AdminReportService reportService;
    @Mock private AdminRoleService roleService;

    private final User admin = new User("Admin", "adm@olp.test", "h", "admin", "active");

    @Test
    void adminCommunicationAndRoleControllers_delegateAndReturnExpectedStatus() {
        AdminCommunicationController comm = new AdminCommunicationController(communicationService);
        NotificationTemplateRequest tplReq = new NotificationTemplateRequest();
        NotificationTemplateResponse tplResp = new NotificationTemplateResponse();
        PlatformAnnouncementRequest annReq = new PlatformAnnouncementRequest();
        PlatformAnnouncementResponse annResp = new PlatformAnnouncementResponse();

        when(communicationService.listTemplates()).thenReturn(List.of(tplResp));
        assertEquals(1, comm.listTemplates().getBody().size());
        when(communicationService.getTemplate("OTP")).thenReturn(tplResp);
        assertSame(tplResp, comm.getTemplate("OTP").getBody());
        when(communicationService.upsertTemplate(admin, "OTP", tplReq)).thenReturn(tplResp);
        assertSame(tplResp, comm.upsertTemplate(admin, "OTP", tplReq).getBody());
        when(communicationService.renderTemplatePreview("OTP", Map.of("k", "v"))).thenReturn(Map.of("body", "hi"));
        assertEquals("hi", comm.previewTemplate("OTP", Map.of("k", "v")).getBody().get("body"));
        when(communicationService.listAnnouncements()).thenReturn(List.of(annResp));
        assertEquals(1, comm.listAnnouncements().getBody().size());
        when(communicationService.broadcastAnnouncement(admin, annReq)).thenReturn(annResp);
        ResponseEntity<PlatformAnnouncementResponse> createdAnn = comm.broadcastAnnouncement(admin, annReq);
        assertEquals(HttpStatus.CREATED, createdAnn.getStatusCode());
        assertSame(annResp, createdAnn.getBody());

        AdminRoleController roles = new AdminRoleController(roleService);
        AdminRoleResponse roleResp = new AdminRoleResponse();
        AssignAdminRoleRequest assignReq = new AssignAdminRoleRequest();
        when(roleService.listAvailablePermissions()).thenReturn(List.of("MANAGE_FINANCE"));
        assertEquals(List.of("MANAGE_FINANCE"), roles.listAvailablePermissions().getBody());
        when(roleService.listAdminUsers()).thenReturn(List.of(roleResp));
        assertEquals(1, roles.listAdminUsers().getBody().size());
        when(roleService.getUserRoleDetails(5)).thenReturn(roleResp);
        assertSame(roleResp, roles.getUserRoleDetails(5).getBody());
        when(roleService.assignOrUpdateRole(admin, 5, assignReq)).thenReturn(roleResp);
        assertSame(roleResp, roles.assignOrUpdateRole(admin, 5, assignReq).getBody());
        when(roleService.revokeAdminRole(admin, 5, "student")).thenReturn(roleResp);
        assertSame(roleResp, roles.revokeAdminRole(admin, 5, "student").getBody());
    }

    @Test
    void adminExamFinanceAndReportControllers_parseInputsSetHeadersAndDelegate() {
        AdminExamController exams = new AdminExamController(examService);
        when(examService.getExamSchedules(10, "SCHEDULED")).thenReturn(List.of());
        assertTrue(exams.getExamSchedules(10, "SCHEDULED").getBody().isEmpty());
        when(examService.getExamMonitoringLogs(admin, 5, true)).thenReturn(List.of());
        assertTrue(exams.getExamMonitoringLogs(admin, 5, true).getBody().isEmpty());
        ExamMonitoringTimelineResponse timeline = new ExamMonitoringTimelineResponse();
        when(examService.getAttemptTimeline(admin, 9)).thenReturn(timeline);
        assertSame(timeline, exams.getAttemptTimeline(admin, 9).getBody());
        when(examService.getFlaggedIncidents(admin, 10, 5, ExamAttemptReviewStatus.ESCALATED)).thenReturn(List.of());
        assertTrue(exams.getFlaggedIncidents(admin, 10, 5, ExamAttemptReviewStatus.ESCALATED).getBody().isEmpty());
        FlaggedAttemptSummaryResponse invResp = new FlaggedAttemptSummaryResponse();
        AdminInvalidateAttemptRequest invReq = new AdminInvalidateAttemptRequest();
        when(examService.invalidateExamAttempt(admin, 9, invReq)).thenReturn(invResp);
        assertSame(invResp, exams.invalidateExamAttempt(admin, 9, invReq).getBody());

        AdminFinanceController finance = new AdminFinanceController(financeService);
        when(financeService.getAllTransactions("payment", "success", "q")).thenReturn(List.of());
        assertTrue(finance.getAllTransactions("payment", "success", "q").getBody().isEmpty());
        RefundQueueResponse qResp = new RefundQueueResponse(List.of(), 0, 0L, java.time.LocalDateTime.now());
        when(financeService.getExceptionalRefundQueue(admin, "pending", "", 0, 20)).thenReturn(qResp);
        assertSame(qResp, finance.getExceptionalRefundQueue(admin, "pending", "", 0, 20).getBody());
        assertThrows(IllegalArgumentException.class, () -> finance.decideExceptionalRefund(admin, "r1", null));
        when(financeService.decideExceptionalRefund(admin, "r1", "approve", "ok", new BigDecimal("199.50")))
                .thenReturn(Map.of("ok", true));
        assertEquals(true, finance.decideExceptionalRefund(admin, "r1",
                Map.of("decision", "approve", "reason", "ok", "approvedAmount", " 199.50 ")).getBody().get("ok"));
        when(financeService.getPricingPolicy()).thenReturn(Map.of("commissionRate", 0.2));
        assertEquals(0.2, finance.getPricingPolicy().getBody().get("commissionRate"));
        PaymentPolicyUpdateRequest polReq = new PaymentPolicyUpdateRequest(BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.TEN);
        when(financeService.updatePricingPolicy(admin, polReq)).thenReturn(Map.of("updated", true));
        assertEquals(true, finance.updatePricingPolicy(admin, polReq).getBody().get("updated"));
        when(financeService.settlePayout(admin, 12)).thenReturn(Map.of("settled", "true"));
        assertEquals("true", finance.settlePayout(admin, 12).getBody().get("settled"));
        when(financeService.haltPayout(admin, 12, "dispute")).thenReturn(Map.of("halted", "true"));
        assertEquals("true", finance.haltPayout(admin, 12, Map.of("reason", "dispute")).getBody().get("halted"));
        when(financeService.unhaltPayout(admin, 12, null)).thenReturn(Map.of("unhalted", "true"));
        assertEquals("true", finance.unhaltPayout(admin, 12, null).getBody().get("unhalted"));

        AdminReportController reports = new AdminReportController(reportService);
        byte[] csv = "h1,h2\n".getBytes(StandardCharsets.UTF_8);
        when(reportService.exportPlatformReport(admin, "CSV"))
                .thenReturn(new AdminReportService.GeneratedReport(csv, "text/csv", "report.csv"));
        ResponseEntity<byte[]> exportResp = reports.exportPlatformReport(admin, "CSV");
        assertEquals("report.csv", exportResp.getHeaders().getContentDisposition().getFilename());
        assertArrayEquals(csv, exportResp.getBody());
    }

    @Test
    void adminModerationConfigAndQuestionReportControllers_delegateAllEndpoints() {
        AdminModerationController moderation = new AdminModerationController(moderationService);
        ContentReportRequest crReq = new ContentReportRequest();
        ContentReportResponse crResp = new ContentReportResponse();
        when(moderationService.reportContent(admin, crReq)).thenReturn(crResp);
        assertEquals(HttpStatus.CREATED, moderation.reportContent(admin, crReq).getStatusCode());
        when(moderationService.getModerationQueue("PENDING", "COURSE", "HIGH")).thenReturn(List.of(crResp));
        assertEquals(1, moderation.getModerationQueue("PENDING", "COURSE", "HIGH").getBody().size());
        when(moderationService.getReportDetails(4)).thenReturn(crResp);
        assertSame(crResp, moderation.getReportDetails(4).getBody());
        ModerationActionRequest maReq = new ModerationActionRequest();
        when(moderationService.moderateContent(admin, 4, maReq)).thenReturn(crResp);
        assertSame(crResp, moderation.moderateContent(admin, 4, maReq).getBody());

        AdminPlatformConfigController config = new AdminPlatformConfigController(configService);
        PlatformSettingsResponse psResp = new PlatformSettingsResponse();
        PlatformSettingsUpdateRequest psReq = new PlatformSettingsUpdateRequest();
        when(configService.getPlatformSettings()).thenReturn(psResp);
        assertSame(psResp, config.getPlatformSettings().getBody());
        when(configService.updatePlatformSettings(admin, psReq)).thenReturn(psResp);
        assertSame(psResp, config.updatePlatformSettings(admin, psReq).getBody());
        IntegrationConfigResponse intResp = new IntegrationConfigResponse();
        IntegrationConfigRequest intReq = new IntegrationConfigRequest();
        when(configService.listIntegrations()).thenReturn(List.of(intResp));
        assertEquals(1, config.listIntegrations().getBody().size());
        when(configService.upsertIntegration(admin, "BREVO", intReq)).thenReturn(intResp);
        assertSame(intResp, config.upsertIntegration(admin, "BREVO", intReq).getBody());
        when(configService.checkIntegrationHealth(admin, "BREVO")).thenReturn(intResp);
        assertSame(intResp, config.checkIntegrationHealth(admin, "BREVO").getBody());
        PrivacyComplianceResponse privResp = new PrivacyComplianceResponse();
        PrivacyComplianceRequest privReq = new PrivacyComplianceRequest();
        when(configService.getPrivacyCompliance()).thenReturn(privResp);
        assertSame(privResp, config.getPrivacyCompliance().getBody());
        when(configService.updatePrivacyCompliance(admin, privReq)).thenReturn(privResp);
        assertSame(privResp, config.updatePrivacyCompliance(admin, privReq).getBody());
        UserDataExportResponse expResp = new UserDataExportResponse();
        when(configService.exportUserData(admin, 7)).thenReturn(expResp);
        assertSame(expResp, config.exportUserData(admin, 7).getBody());
        ApiResponse apiResp = new ApiResponse(true, "Anonymized");
        when(configService.anonymizeUserForCompliance(admin, 7)).thenReturn(apiResp);
        assertSame(apiResp, config.anonymizeUserForCompliance(admin, 7).getBody());

        AdminQuestionReportController qReports = new AdminQuestionReportController(questionReportService);
        when(questionReportService.getEscalatedReports(admin, 10, ReportedQuestionStatus.ESCALATED)).thenReturn(List.of());
        assertTrue(qReports.getEscalatedReports(admin, 10, ReportedQuestionStatus.ESCALATED).getBody().isEmpty());
        when(questionReportService.runSlaEscalationCheck(admin)).thenReturn(Map.of("escalated", 2));
        assertEquals(2, qReports.runSlaEscalationCheck(admin).getBody().get("escalated"));
        AdminQuestionReportOverrideRequest ovReq = new AdminQuestionReportOverrideRequest();
        AdminQuestionReportOverrideResponse ovResp = new AdminQuestionReportOverrideResponse();
        when(questionReportService.overrideAndFinalize(admin, 3, ovReq)).thenReturn(ovResp);
        assertSame(ovResp, qReports.overrideAndFinalize(admin, 3, ovReq).getBody());
    }
}
