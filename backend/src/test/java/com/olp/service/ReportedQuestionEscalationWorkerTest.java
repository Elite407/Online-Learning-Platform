package com.olp.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class ReportedQuestionEscalationWorkerTest {

    @Test
    void runEscalationScan_delegatesToAlertService() {
        ReportedQuestionAlertService alertService = mock(ReportedQuestionAlertService.class);
        when(alertService.escalateUnresolvedReports()).thenReturn(3);

        ReportedQuestionEscalationWorker worker = new ReportedQuestionEscalationWorker(alertService);
        int escalated = worker.runEscalationScan();

        assertEquals(3, escalated);
        verify(alertService, times(1)).escalateUnresolvedReports();
    }
}
