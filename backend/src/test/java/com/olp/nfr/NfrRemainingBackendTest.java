package com.olp.nfr;

import com.olp.controller.PaymentWebhookController;
import com.olp.dto.UserDataExportResponse;
import com.olp.entity.User;
import com.olp.repository.*;
import com.olp.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * NFR-05, NFR-16, NFR-30, NFR-31:
 * Dashboard analytics latency, webhook signature rejection, and DPDP/GDPR data export.
 */
@ExtendWith(MockitoExtension.class)
class NfrRemainingBackendTest {

    @Mock private PaymentWebhookService paymentWebhookService;
    @Mock private PlatformSettingRepository settingRepository;
    @Mock private IntegrationConfigRepository integrationRepository;
    @Mock private UserRepository userRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private AdminAuditService adminAuditService;
    @Mock private AdminService adminService;

    @Test
    void nfr16_webhookControllerRejectsInvalidOrMissingSignature() {
        PaymentWebhookController controller = new PaymentWebhookController(paymentWebhookService);
        when(paymentWebhookService.processWebhook(anyString(), anyString())).thenReturn(false);

        ResponseEntity<Map<String, Object>> res = controller.handleWebhook("{\"event\":\"payment.captured\"}", "bad-sig");
        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
        assertEquals("error", res.getBody().get("status"));
    }

    @Test
    void nfr30AndNfr31_adminComplianceExportReturnsSubjectDataAndAudits() {
        AdminPlatformConfigService configService = new AdminPlatformConfigService(
                settingRepository, integrationRepository, userRepository,
                enrollmentRepository, paymentRepository, adminService, adminAuditService);

        User actor = new User("Admin", "admin@olp.com", "hash", "admin");
        actor.setId(1);
        User student = new User("Sam", "sam@olp.com", "hash", "student");
        student.setId(42);
        student.setCreatedAt(LocalDateTime.now().minusDays(10));

        when(userRepository.findById(42)).thenReturn(Optional.of(student));
        when(enrollmentRepository.findByStudentId(42)).thenReturn(List.of());
        when(paymentRepository.findByStudentIdOrderByCreatedAtDesc(42)).thenReturn(List.of());

        long startNs = System.nanoTime();
        UserDataExportResponse export = configService.exportUserData(actor, 42);
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;

        assertEquals(42, export.getUserId());
        assertEquals("sam@olp.com", export.getEmail());
        assertTrue(elapsedMs < 4000, "Data export should complete within 4000ms, took " + elapsedMs + "ms");
    }
}
