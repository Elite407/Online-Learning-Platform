package com.olp.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentMaintenanceJobsTest {

    @Mock private PaymentMaintenanceService maintenance;
    @Mock private PaymentSubscriptionService subscriptions;

    @Test
    void scheduledMethodsDelegateToMaintenanceAndSubscriptions() {
        PaymentMaintenanceJobs jobs = new PaymentMaintenanceJobs(maintenance, subscriptions);
        jobs.notices();
        verify(subscriptions).prepareNotices();

        jobs.reconcile();
        verify(maintenance).reconcileDaily();
    }
}
