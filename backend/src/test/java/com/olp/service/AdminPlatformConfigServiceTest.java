package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.IntegrationConfig;
import com.olp.entity.PlatformSetting;
import com.olp.entity.User;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminPlatformConfigServiceTest {

    @Mock private PlatformSettingRepository settingRepository;
    @Mock private IntegrationConfigRepository integrationRepository;
    @Mock private UserRepository userRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private AdminService adminService;
    @Mock private AdminAuditService adminAuditService;

    private AdminPlatformConfigService service;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new AdminPlatformConfigService(
                settingRepository, integrationRepository, userRepository,
                enrollmentRepository, paymentRepository, adminService, adminAuditService);
        admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);
    }

    @Test
    void updatePlatformSettings_Success() {
        when(settingRepository.findBySettingKey(anyString())).thenReturn(Optional.empty());
        when(settingRepository.save(any(PlatformSetting.class))).thenAnswer(inv -> inv.getArgument(0));
        when(settingRepository.findByCategoryOrderBySettingKeyAsc("PLATFORM")).thenReturn(List.of(
                new PlatformSetting("certificate.template", "MODERN_DARK", "PLATFORM", null, admin),
                new PlatformSetting("ai_assistant.enabled", "false", "PLATFORM", null, admin)
        ));

        PlatformSettingsUpdateRequest req = new PlatformSettingsUpdateRequest();
        req.setCertificateTemplate("MODERN_DARK");
        req.setAiAssistantEnabled(false);

        PlatformSettingsResponse res = service.updatePlatformSettings(admin, req);
        assertEquals("MODERN_DARK", res.getCertificateTemplate());
        assertFalse(res.isAiAssistantEnabled());
        verify(settingRepository, times(2)).save(any(PlatformSetting.class));
    }

    @Test
    void upsertIntegration_MasksApiKey() {
        when(integrationRepository.findByIntegrationType("AI_SERVICE")).thenReturn(Optional.empty());
        when(integrationRepository.save(any(IntegrationConfig.class))).thenAnswer(inv -> inv.getArgument(0));

        IntegrationConfigRequest req = new IntegrationConfigRequest();
        req.setProviderName("OpenAI");
        req.setEnabled(true);
        req.setEndpointUrl("https://api.openai.com/v1");
        req.setApiKey("sk-test-secret-9876");

        IntegrationConfigResponse res = service.upsertIntegration(admin, "AI_SERVICE", req);
        assertEquals("****9876", res.getMaskedApiKey());
        assertEquals("CONFIGURED", res.getStatus());
    }

    @Test
    void updatePrivacyCompliance_InvalidDays_Throws() {
        PrivacyComplianceRequest req = new PrivacyComplianceRequest();
        req.setAuditLogRetentionDays(0);

        assertThrows(IllegalArgumentException.class,
                () -> service.updatePrivacyCompliance(admin, req));
    }

    @Test
    void exportUserData_Success() {
        User student = new User("Alice", "alice@olp.com", "hash", "student", "active");
        student.setId(5);
        when(userRepository.findById(5)).thenReturn(Optional.of(student));
        when(enrollmentRepository.findByStudentId(5)).thenReturn(List.of());
        when(paymentRepository.findByStudentIdOrderByCreatedAtDesc(5)).thenReturn(List.of());

        UserDataExportResponse res = service.exportUserData(admin, 5);
        assertEquals(5, res.getUserId());
        assertEquals("alice@olp.com", res.getEmail());
    }
}
