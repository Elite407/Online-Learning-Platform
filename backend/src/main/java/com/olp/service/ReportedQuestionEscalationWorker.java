package com.olp.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled background worker that automatically escalates unresolved student
 * question disputes past their 72-hour SLA deadline (Issue #317, FR-A15).
 */
@Component
public class ReportedQuestionEscalationWorker {

    private static final Logger log = LoggerFactory.getLogger(ReportedQuestionEscalationWorker.class);

    private final ReportedQuestionAlertService alertService;

    public ReportedQuestionEscalationWorker(ReportedQuestionAlertService alertService) {
        this.alertService = alertService;
    }

    @Scheduled(fixedDelayString = "${app.moderation.escalation-check-ms:300000}")
    public int runEscalationScan() {
        int escalated = alertService.escalateUnresolvedReports();
        if (escalated > 0) {
            log.info("[SLA Worker] Automatically escalated {} overdue reported question(s) to admin queue.", escalated);
        }
        return escalated;
    }
}
