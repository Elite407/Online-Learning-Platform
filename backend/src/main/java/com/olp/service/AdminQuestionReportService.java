package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.ReportedQuestionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Service for Phase 5 Admin Question Reporting Oversight:
 * - ADM-039 (FR-A15): View escalated / overdue unresolved question reports and trigger SLA checks
 * - ADM-040 (FR-A16): Override or finalize a disputed question report decision and trigger re-grade
 */
@Service
public class AdminQuestionReportService {

    private final ReportedQuestionRepository reportedQuestionRepository;
    private final ReportedQuestionAlertService alertService;
    private final ReportedQuestionReviewService reviewService;
    private final QuestionCorrectionService correctionService;
    private final AdminAuditService adminAuditService;
    private final NotificationService notificationService;

    @Autowired
    public AdminQuestionReportService(
            ReportedQuestionRepository reportedQuestionRepository,
            ReportedQuestionAlertService alertService,
            ReportedQuestionReviewService reviewService,
            QuestionCorrectionService correctionService,
            @Autowired(required = false) AdminAuditService adminAuditService,
            @Autowired(required = false) NotificationService notificationService) {
        this.reportedQuestionRepository = reportedQuestionRepository;
        this.alertService = alertService;
        this.reviewService = reviewService;
        this.correctionService = correctionService;
        this.adminAuditService = adminAuditService;
        this.notificationService = notificationService;
    }

    /**
     * ADM-039: List escalated question reports (or filter by course/status).
     */
    @Transactional(readOnly = true)
    public List<ReportedQuestionInboxResponse> getEscalatedReports(User admin, Integer courseId, ReportedQuestionStatus status) {
        ReportedQuestionStatus effectiveStatus = (status != null) ? status : ReportedQuestionStatus.ESCALATED;
        return reviewService.getReportedQuestions(admin, courseId, null, null, effectiveStatus);
    }

    /**
     * ADM-039: Trigger SLA escalation check for unresolved reports past their deadline.
     */
    @Transactional
    public Map<String, Object> runSlaEscalationCheck(User admin) {
        int escalatedCount = alertService.escalateUnresolvedReports();
        if (adminAuditService != null) {
            adminAuditService.recordLog(admin, "QUESTION_REPORT_SLA_CHECK", "REPORTED_QUESTION", "ALL",
                    "SLA Escalation", "Escalated " + escalatedCount + " overdue unresolved reports",
                    null, String.valueOf(escalatedCount), null);
        }
        return Map.of("message", "SLA escalation check completed", "escalatedCount", escalatedCount);
    }

    /**
     * ADM-040: Override/finalize a disputed question report decision and optionally re-grade affected attempts.
     */
    @Transactional
    public AdminQuestionReportOverrideResponse overrideAndFinalize(
            User admin, Integer reportedQuestionId, AdminQuestionReportOverrideRequest request) {
        if (request == null || request.getAction() == null) {
            throw new IllegalArgumentException("Override action (CORRECT, INVALIDATE, DISMISS) is required");
        }
        if (request.getComment() == null || request.getComment().isBlank()) {
            throw new IllegalArgumentException("Override justification comment is required");
        }

        ReportedQuestion rq = reportedQuestionRepository.findById(reportedQuestionId)
                .orElseThrow(() -> new ResourceNotFoundException("Reported question not found: " + reportedQuestionId));
        String prevStatus = rq.getStatus() != null ? rq.getStatus().name() : "UNKNOWN";

        ReportedQuestionReviewRequest reviewReq = new ReportedQuestionReviewRequest(
                request.getAction(), "[ADMIN OVERRIDE] " + request.getComment().trim());
        ReportedQuestionDetailResponse detail = reviewService.reviewReportedQuestion(admin, reportedQuestionId, reviewReq);

        ApplyQuestionCorrectionResponse correctionResp = null;
        if (request.isApplyRegrade() && request.getAction() != ReportedQuestionReviewAction.DISMISS) {
            ApplyQuestionCorrectionRequest corrReq = new ApplyQuestionCorrectionRequest(
                    request.getCorrectionPolicy(),
                    "[ADMIN OVERRIDE] " + request.getComment().trim(),
                    request.getNotifyStudents()
            );
            correctionResp = correctionService.applyCorrection(admin, reportedQuestionId, corrReq);
        }

        if (adminAuditService != null) {
            adminAuditService.recordLog(admin, "QUESTION_REPORT_OVERRIDDEN", "REPORTED_QUESTION",
                    String.valueOf(reportedQuestionId), "Question #" + rq.getQuestionId(),
                    "Admin override action=" + request.getAction() + ", regrade=" + request.isApplyRegrade(),
                    prevStatus, detail.getStatus() != null ? detail.getStatus().name() : request.getAction().name(), null);
        }

        if (notificationService != null && rq.getCourse() != null && rq.getCourse().getInstructor() != null) {
            notificationService.notify(
                    rq.getCourse().getInstructor(),
                    "QUESTION_REPORT_ADMIN_OVERRIDE",
                    new NotificationPayload(
                            "Admin Override on Reported Question",
                            "An administrator finalized question report #" + reportedQuestionId
                                    + " with action " + request.getAction() + ". Reason: " + request.getComment().trim(),
                            "/instructor/reported-questions/" + reportedQuestionId,
                            true
                    )
            );
        }

        return new AdminQuestionReportOverrideResponse(detail, correctionResp,
                "Admin override applied successfully");
    }
}
