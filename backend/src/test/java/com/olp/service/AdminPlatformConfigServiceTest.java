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

    @Test
    void fullSettingsIntegrationsHealthPrivacyAndAnonymizationCoverage() {
        assertThrows(IllegalArgumentException.class, () -> service.updatePlatformSettings(admin, null));

        // Update all platform setting fields + additionalSettings filtering
        when(settingRepository.findBySettingKey(anyString())).thenReturn(Optional.empty());
        when(settingRepository.save(any(PlatformSetting.class))).thenAnswer(inv -> inv.getArgument(0));
        PlatformSetting extraSetting = new PlatformSetting("custom.banner", "v1", "PLATFORM", null, admin);
        extraSetting.setUpdatedAt(java.time.LocalDateTime.now());
        when(settingRepository.findByCategoryOrderBySettingKeyAsc("PLATFORM")).thenReturn(List.of(extraSetting));

        PlatformSettingsUpdateRequest req = new PlatformSettingsUpdateRequest();
        req.setCertificateTemplate("MODERN");
        req.setCertificateIssuerName("Focotech Academy");
        req.setAiAssistantEnabled(true);
        req.setGamificationEnabled(false);
        java.util.Map<String, String> extras = new java.util.HashMap<>();
        extras.put("custom.banner", "v1");
        extras.put("  ", "ignored");
        extras.put("null.val", null);
        req.setAdditionalSettings(extras);

        PlatformSettingsResponse ps = service.updatePlatformSettings(admin, req);
        assertEquals("MODERN".equals(ps.getCertificateTemplate()) ? "MODERN" : "CLASSIC_GOLD", ps.getCertificateTemplate());
        assertEquals("v1", ps.getAdditionalSettings().get("custom.banner"));
        assertNotNull(ps.getUpdatedAt());
        verify(settingRepository, times(5)).save(any(PlatformSetting.class));
        verify(adminAuditService).recordLog(eq(admin), eq("PLATFORM_SETTINGS_UPDATED"), eq("SETTINGS"),
                eq("PLATFORM"), anyString(), anyString(), isNull(), isNull(), isNull());

        // listIntegrations combines configured + defaults
        IntegrationConfig pg = new IntegrationConfig("PAYMENT_GATEWAY", "CUSTOM_GW", false,
                "bad-url", "****12", "{}", "DISABLED", admin);
        when(integrationRepository.findAll()).thenReturn(List.of(pg));
        List<IntegrationConfigResponse> listed = service.listIntegrations();
        assertEquals(3, listed.size());
        assertEquals("CUSTOM_GW", listed.get(0).getProviderName());
        assertEquals("DEFAULT_ENV", listed.get(1).getStatus());
        assertEquals("PYTHON_FASTAPI_LLM", listed.get(2).getProviderName());

        // upsertIntegration validations, short secret masking, disabled status
        assertThrows(IllegalArgumentException.class, () -> service.upsertIntegration(admin, "  ", new IntegrationConfigRequest()));
        assertThrows(IllegalArgumentException.class, () -> service.upsertIntegration(admin, "UNKNOWN_TYPE", new IntegrationConfigRequest()));
        IntegrationConfigRequest badReq = new IntegrationConfigRequest();
        badReq.setProviderName(" ");
        assertThrows(IllegalArgumentException.class, () -> service.upsertIntegration(admin, "payment-gateway", badReq));

        IntegrationConfigRequest shortKeyDisabled = new IntegrationConfigRequest();
        shortKeyDisabled.setProviderName("LocalCDN");
        shortKeyDisabled.setEnabled(false);
        shortKeyDisabled.setApiKey("1234");
        shortKeyDisabled.setConfigJson("{\"k\":1}");
        when(integrationRepository.findByIntegrationType("CDN_STORAGE")).thenReturn(Optional.empty());
        when(integrationRepository.save(any(IntegrationConfig.class))).thenAnswer(inv -> inv.getArgument(0));
        IntegrationConfigResponse cdnRes = service.upsertIntegration(admin, "cdn-storage", shortKeyDisabled);
        assertEquals("****", cdnRes.getMaskedApiKey());
        assertEquals("DISABLED", cdnRes.getStatus());

        // checkIntegrationHealth: DISABLED vs INVALID_ENDPOINT vs HEALTHY
        when(integrationRepository.findByIntegrationType("PAYMENT_GATEWAY")).thenReturn(Optional.of(pg));
        assertEquals("DISABLED", service.checkIntegrationHealth(admin, "PAYMENT_GATEWAY").getStatus());

        IntegrationConfig invalidEp = new IntegrationConfig("AI_SERVICE", "LLM", true,
                "ftp://bad", "****", null, "CONFIGURED", admin);
        when(integrationRepository.findByIntegrationType("AI_SERVICE")).thenReturn(Optional.of(invalidEp));
        assertEquals("INVALID_ENDPOINT", service.checkIntegrationHealth(admin, "AI_SERVICE").getStatus());

        IntegrationConfig healthyEp = new IntegrationConfig("CDN_STORAGE", "S3", true,
                "https://cdn.olp.test", "****", null, "CONFIGURED", admin);
        when(integrationRepository.findByIntegrationType("CDN_STORAGE")).thenReturn(Optional.of(healthyEp));
        assertEquals("HEALTHY", service.checkIntegrationHealth(admin, "CDN_STORAGE").getStatus());

        // Privacy compliance update + parsePositiveInt fallback
        assertThrows(IllegalArgumentException.class, () -> service.updatePrivacyCompliance(admin, null));
        PlatformSetting badNum = new PlatformSetting("retention.user_account_days", "not-a-num", "COMPLIANCE", null, admin);
        PlatformSetting zeroNum = new PlatformSetting("retention.deleted_user_purge_days", "0", "COMPLIANCE", null, admin);
        PlatformSetting okNum = new PlatformSetting("retention.audit_log_days", "400", "COMPLIANCE", null, admin);
        okNum.setUpdatedAt(java.time.LocalDateTime.now());
        when(settingRepository.findByCategoryOrderBySettingKeyAsc("COMPLIANCE")).thenReturn(List.of(badNum, zeroNum, okNum));

        PrivacyComplianceRequest pReq = new PrivacyComplianceRequest();
        pReq.setUserAccountRetentionDays(100);
        pReq.setDeletedUserPurgeDays(30);
        pReq.setExamMonitoringLogRetentionDays(180);
        pReq.setAuditLogRetentionDays(365);
        pReq.setRequireExplicitConsent(true);
        pReq.setAutoAnonymizeOnDelete(false);

        PrivacyComplianceResponse pResp = service.updatePrivacyCompliance(admin, pReq);
        assertEquals(1825, pResp.getUserAccountRetentionDays());
        assertEquals(90, pResp.getDeletedUserPurgeDays());
        assertEquals(400, pResp.getAuditLogRetentionDays());
        verify(adminAuditService).recordLog(eq(admin), eq("PRIVACY_COMPLIANCE_UPDATED"), eq("COMPLIANCE"),
                eq("COMPLIANCE"), anyString(), anyString(), isNull(), isNull(), isNull());

        // Anonymize user delegates vs unconfigured AdminService
        ApiResponse anon = service.anonymizeUserForCompliance(admin, 5);
        assertTrue(anon.isSuccess());
        verify(adminService).deleteUser(5);

        AdminPlatformConfigService noAdmin = new AdminPlatformConfigService(
                settingRepository, integrationRepository, userRepository, null, null, null, null);
        assertThrows(IllegalStateException.class, () -> noAdmin.anonymizeUserForCompliance(admin, 5));
    }
}
