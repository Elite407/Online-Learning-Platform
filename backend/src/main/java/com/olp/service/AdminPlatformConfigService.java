package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.IntegrationConfig;
import com.olp.entity.PlatformSetting;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Service covering:
 * - ADM-032 (FR-A29): Platform-wide settings (certificate templates, AI assistant availability, gamification toggle)
 * - ADM-048 (FR-A32): Third-party integrations (PAYMENT_GATEWAY, CDN_STORAGE, AI_SERVICE) with masked credentials
 * - ADM-034 (FR-A30): Data-retention and privacy-compliance policies, export, and erasure
 */
@Service
public class AdminPlatformConfigService {

    private static final String CAT_PLATFORM = "PLATFORM";
    private static final String CAT_COMPLIANCE = "COMPLIANCE";

    private static final String KEY_CERT_TEMPLATE = "certificate.template";
    private static final String KEY_CERT_ISSUER = "certificate.issuer_name";
    private static final String KEY_AI_ENABLED = "ai_assistant.enabled";
    private static final String KEY_GAMIFICATION_ENABLED = "gamification.enabled";

    private static final String KEY_RET_USER_DAYS = "retention.user_account_days";
    private static final String KEY_RET_PURGE_DAYS = "retention.deleted_user_purge_days";
    private static final String KEY_RET_EXAM_LOG_DAYS = "retention.exam_monitoring_log_days";
    private static final String KEY_RET_AUDIT_DAYS = "retention.audit_log_days";
    private static final String KEY_PRIV_CONSENT = "privacy.require_explicit_consent";
    private static final String KEY_PRIV_AUTO_ANON = "privacy.auto_anonymize_on_delete";

    private static final Set<String> ALLOWED_INTEGRATION_TYPES = Set.of("PAYMENT_GATEWAY", "CDN_STORAGE", "AI_SERVICE");

    private final PlatformSettingRepository settingRepository;
    private final IntegrationConfigRepository integrationRepository;
    private final UserRepository userRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final PaymentRepository paymentRepository;
    private final AdminService adminService;
    private final AdminAuditService adminAuditService;

    @Autowired
    public AdminPlatformConfigService(
            PlatformSettingRepository settingRepository,
            IntegrationConfigRepository integrationRepository,
            UserRepository userRepository,
            @Autowired(required = false) EnrollmentRepository enrollmentRepository,
            @Autowired(required = false) PaymentRepository paymentRepository,
            @Autowired(required = false) AdminService adminService,
            @Autowired(required = false) AdminAuditService adminAuditService) {
        this.settingRepository = settingRepository;
        this.integrationRepository = integrationRepository;
        this.userRepository = userRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.paymentRepository = paymentRepository;
        this.adminService = adminService;
        this.adminAuditService = adminAuditService;
    }

    // =========================================================================
    // ADM-032: Platform-wide Settings
    // =========================================================================

    @Transactional(readOnly = true)
    public PlatformSettingsResponse getPlatformSettings() {
        List<PlatformSetting> settings = settingRepository.findByCategoryOrderBySettingKeyAsc(CAT_PLATFORM);
        Map<String, String> map = new LinkedHashMap<>();
        LocalDateTime latest = null;
        for (PlatformSetting s : settings) {
            map.put(s.getSettingKey(), s.getSettingValue());
            if (latest == null || (s.getUpdatedAt() != null && s.getUpdatedAt().isAfter(latest))) {
                latest = s.getUpdatedAt();
            }
        }

        String certTemplate = map.getOrDefault(KEY_CERT_TEMPLATE, "CLASSIC_GOLD");
        String certIssuer = map.getOrDefault(KEY_CERT_ISSUER, "Online Learning Platform");
        boolean aiEnabled = Boolean.parseBoolean(map.getOrDefault(KEY_AI_ENABLED, "true"));
        boolean gamifEnabled = Boolean.parseBoolean(map.getOrDefault(KEY_GAMIFICATION_ENABLED, "true"));

        Map<String, String> extras = new LinkedHashMap<>(map);
        extras.remove(KEY_CERT_TEMPLATE);
        extras.remove(KEY_CERT_ISSUER);
        extras.remove(KEY_AI_ENABLED);
        extras.remove(KEY_GAMIFICATION_ENABLED);

        return new PlatformSettingsResponse(certTemplate, certIssuer, aiEnabled, gamifEnabled, extras, latest);
    }

    @Transactional
    public PlatformSettingsResponse updatePlatformSettings(User actor, PlatformSettingsUpdateRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Platform settings update request is required");
        }
        if (request.getCertificateTemplate() != null && !request.getCertificateTemplate().isBlank()) {
            upsertSetting(KEY_CERT_TEMPLATE, request.getCertificateTemplate().trim(), CAT_PLATFORM,
                    "Default certificate template identifier", actor);
        }
        if (request.getCertificateIssuerName() != null && !request.getCertificateIssuerName().isBlank()) {
            upsertSetting(KEY_CERT_ISSUER, request.getCertificateIssuerName().trim(), CAT_PLATFORM,
                    "Certificate issuer display name", actor);
        }
        if (request.getAiAssistantEnabled() != null) {
            upsertSetting(KEY_AI_ENABLED, String.valueOf(request.getAiAssistantEnabled()), CAT_PLATFORM,
                    "Global AI assistant availability", actor);
        }
        if (request.getGamificationEnabled() != null) {
            upsertSetting(KEY_GAMIFICATION_ENABLED, String.valueOf(request.getGamificationEnabled()), CAT_PLATFORM,
                    "Global gamification feature toggle", actor);
        }
        if (request.getAdditionalSettings() != null) {
            for (Map.Entry<String, String> entry : request.getAdditionalSettings().entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null) {
                    upsertSetting(entry.getKey().trim(), entry.getValue(), CAT_PLATFORM, null, actor);
                }
            }
        }

        if (adminAuditService != null) {
            adminAuditService.recordLog(actor, "PLATFORM_SETTINGS_UPDATED", "SETTINGS", CAT_PLATFORM,
                    "Platform Settings", "Updated platform-wide settings", null, null, null);
        }
        return getPlatformSettings();
    }

    // =========================================================================
    // ADM-048: Third-Party Integrations
    // =========================================================================

    @Transactional(readOnly = true)
    public List<IntegrationConfigResponse> listIntegrations() {
        Map<String, IntegrationConfig> existing = new LinkedHashMap<>();
        for (IntegrationConfig cfg : integrationRepository.findAll()) {
            existing.put(cfg.getIntegrationType().toUpperCase(Locale.ROOT), cfg);
        }
        List<IntegrationConfigResponse> result = new ArrayList<>();
        for (String type : List.of("PAYMENT_GATEWAY", "CDN_STORAGE", "AI_SERVICE")) {
            IntegrationConfig cfg = existing.get(type);
            if (cfg != null) {
                result.add(toIntegrationResponse(cfg));
            } else {
                result.add(new IntegrationConfigResponse(type, defaultProvider(type), true, null,
                        null, null, "DEFAULT_ENV", null, null));
            }
        }
        return result;
    }

    @Transactional
    public IntegrationConfigResponse upsertIntegration(User actor, String integrationType, IntegrationConfigRequest request) {
        String normalizedType = normalizeIntegrationType(integrationType);
        if (request == null || request.getProviderName() == null || request.getProviderName().isBlank()) {
            throw new IllegalArgumentException("providerName is required");
        }

        IntegrationConfig cfg = integrationRepository.findByIntegrationType(normalizedType)
                .orElseGet(() -> new IntegrationConfig(normalizedType, request.getProviderName().trim(),
                        true, null, null, null, "CONFIGURED", actor));

        String prevState = "provider=" + cfg.getProviderName() + ", enabled=" + cfg.isEnabled();
        cfg.setProviderName(request.getProviderName().trim());
        if (request.getEnabled() != null) {
            cfg.setEnabled(request.getEnabled());
        }
        if (request.getEndpointUrl() != null) {
            cfg.setEndpointUrl(request.getEndpointUrl().trim());
        }
        if (request.getConfigJson() != null) {
            cfg.setConfigJson(request.getConfigJson());
        }
        if (request.getApiKey() != null && !request.getApiKey().isBlank()) {
            cfg.setMaskedApiKey(maskSecret(request.getApiKey().trim()));
        }
        cfg.setStatus(cfg.isEnabled() ? "CONFIGURED" : "DISABLED");
        cfg.setUpdatedBy(actor);
        IntegrationConfig saved = integrationRepository.save(cfg);

        if (adminAuditService != null) {
            adminAuditService.recordLog(actor, "INTEGRATION_UPDATED", "INTEGRATION", normalizedType,
                    saved.getProviderName(), "Updated third-party integration configuration",
                    prevState, "provider=" + saved.getProviderName() + ", enabled=" + saved.isEnabled(), null);
        }
        return toIntegrationResponse(saved);
    }

    @Transactional
    public IntegrationConfigResponse checkIntegrationHealth(User actor, String integrationType) {
        String normalizedType = normalizeIntegrationType(integrationType);
        IntegrationConfig cfg = integrationRepository.findByIntegrationType(normalizedType)
                .orElseGet(() -> new IntegrationConfig(normalizedType, defaultProvider(normalizedType),
                        true, null, null, null, "CONFIGURED", actor));

        String status;
        if (!cfg.isEnabled()) {
            status = "DISABLED";
        } else if (cfg.getEndpointUrl() != null && !cfg.getEndpointUrl().isBlank()) {
            status = (cfg.getEndpointUrl().startsWith("http://") || cfg.getEndpointUrl().startsWith("https://"))
                    ? "HEALTHY"
                    : "INVALID_ENDPOINT";
        } else {
            status = "HEALTHY";
        }

        cfg.setStatus(status);
        cfg.setLastCheckedAt(LocalDateTime.now());
        cfg.setUpdatedBy(actor);
        IntegrationConfig saved = integrationRepository.save(cfg);

        if (adminAuditService != null) {
            adminAuditService.recordLog(actor, "INTEGRATION_HEALTH_CHECKED", "INTEGRATION", normalizedType,
                    saved.getProviderName(), "Health check status: " + status, null, status, null);
        }
        return toIntegrationResponse(saved);
    }

    // =========================================================================
    // ADM-034: Data-Retention & Privacy Compliance
    // =========================================================================

    @Transactional(readOnly = true)
    public PrivacyComplianceResponse getPrivacyCompliance() {
        List<PlatformSetting> settings = settingRepository.findByCategoryOrderBySettingKeyAsc(CAT_COMPLIANCE);
        Map<String, String> map = new HashMap<>();
        LocalDateTime latest = null;
        for (PlatformSetting s : settings) {
            map.put(s.getSettingKey(), s.getSettingValue());
            if (latest == null || (s.getUpdatedAt() != null && s.getUpdatedAt().isAfter(latest))) {
                latest = s.getUpdatedAt();
            }
        }
        return new PrivacyComplianceResponse(
                parsePositiveInt(map.get(KEY_RET_USER_DAYS), 1825),
                parsePositiveInt(map.get(KEY_RET_PURGE_DAYS), 90),
                parsePositiveInt(map.get(KEY_RET_EXAM_LOG_DAYS), 365),
                parsePositiveInt(map.get(KEY_RET_AUDIT_DAYS), 730),
                Boolean.parseBoolean(map.getOrDefault(KEY_PRIV_CONSENT, "true")),
                Boolean.parseBoolean(map.getOrDefault(KEY_PRIV_AUTO_ANON, "true")),
                latest
        );
    }

    @Transactional
    public PrivacyComplianceResponse updatePrivacyCompliance(User actor, PrivacyComplianceRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Privacy compliance request is required");
        }
        if (request.getUserAccountRetentionDays() != null) {
            validatePositiveDays("userAccountRetentionDays", request.getUserAccountRetentionDays());
            upsertSetting(KEY_RET_USER_DAYS, String.valueOf(request.getUserAccountRetentionDays()), CAT_COMPLIANCE,
                    "Active/inactive user account retention days", actor);
        }
        if (request.getDeletedUserPurgeDays() != null) {
            validatePositiveDays("deletedUserPurgeDays", request.getDeletedUserPurgeDays());
            upsertSetting(KEY_RET_PURGE_DAYS, String.valueOf(request.getDeletedUserPurgeDays()), CAT_COMPLIANCE,
                    "Retention days before soft-deleted records purge", actor);
        }
        if (request.getExamMonitoringLogRetentionDays() != null) {
            validatePositiveDays("examMonitoringLogRetentionDays", request.getExamMonitoringLogRetentionDays());
            upsertSetting(KEY_RET_EXAM_LOG_DAYS, String.valueOf(request.getExamMonitoringLogRetentionDays()), CAT_COMPLIANCE,
                    "Exam proctoring/monitoring log retention days", actor);
        }
        if (request.getAuditLogRetentionDays() != null) {
            validatePositiveDays("auditLogRetentionDays", request.getAuditLogRetentionDays());
            upsertSetting(KEY_RET_AUDIT_DAYS, String.valueOf(request.getAuditLogRetentionDays()), CAT_COMPLIANCE,
                    "Administrative audit log retention days (min 365 per NFR-19)", actor);
        }
        if (request.getRequireExplicitConsent() != null) {
            upsertSetting(KEY_PRIV_CONSENT, String.valueOf(request.getRequireExplicitConsent()), CAT_COMPLIANCE,
                    "Require explicit privacy consent", actor);
        }
        if (request.getAutoAnonymizeOnDelete() != null) {
            upsertSetting(KEY_PRIV_AUTO_ANON, String.valueOf(request.getAutoAnonymizeOnDelete()), CAT_COMPLIANCE,
                    "Auto-anonymize user PII on deletion", actor);
        }

        if (adminAuditService != null) {
            adminAuditService.recordLog(actor, "PRIVACY_COMPLIANCE_UPDATED", "COMPLIANCE", CAT_COMPLIANCE,
                    "Privacy & Retention Policy", "Updated data-retention and privacy settings", null, null, null);
        }
        return getPrivacyCompliance();
    }

    @Transactional(readOnly = true)
    public UserDataExportResponse exportUserData(User actor, Integer userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        long enrollments = enrollmentRepository != null ? enrollmentRepository.findByStudentId(userId).size() : 0L;
        long payments = paymentRepository != null ? paymentRepository.findByStudentIdOrderByCreatedAtDesc(userId).size() : 0L;

        if (adminAuditService != null) {
            adminAuditService.recordLog(actor, "PRIVACY_DATA_EXPORTED", "USER", String.valueOf(userId),
                    user.getName(), "Exported user data subject summary", null, null, null);
        }
        return new UserDataExportResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getRole(),
                user.getAccountStatus(),
                user.isDeleted(),
                user.getCreatedAt(),
                enrollments,
                payments,
                LocalDateTime.now()
        );
    }

    @Transactional
    public ApiResponse anonymizeUserForCompliance(User actor, Integer userId) {
        if (adminService == null) {
            throw new IllegalStateException("AdminService is not configured");
        }
        adminService.deleteUser(userId);
        return new ApiResponse(true, "User account " + userId + " anonymized and soft-deleted for privacy compliance");
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private void upsertSetting(String key, String value, String category, String description, User actor) {
        PlatformSetting setting = settingRepository.findBySettingKey(key)
                .orElseGet(() -> new PlatformSetting(key, value, category, description, actor));
        setting.setSettingValue(value);
        setting.setCategory(category);
        if (description != null) {
            setting.setDescription(description);
        }
        setting.setUpdatedBy(actor);
        settingRepository.save(setting);
    }

    private String normalizeIntegrationType(String type) {
        if (type == null || type.isBlank()) {
            throw new IllegalArgumentException("Integration type is required");
        }
        String normalized = type.trim().toUpperCase(Locale.ROOT).replace("-", "_");
        if (!ALLOWED_INTEGRATION_TYPES.contains(normalized)) {
            throw new IllegalArgumentException("Unsupported integration type '" + type
                    + "'. Allowed: PAYMENT_GATEWAY, CDN_STORAGE, AI_SERVICE");
        }
        return normalized;
    }

    private String defaultProvider(String type) {
        return switch (type) {
            case "PAYMENT_GATEWAY" -> "RAZORPAY_SIMULATED";
            case "CDN_STORAGE" -> "LOCAL_PRESIGNED";
            case "AI_SERVICE" -> "PYTHON_FASTAPI_LLM";
            default -> "UNKNOWN";
        };
    }

    private String maskSecret(String raw) {
        if (raw.length() <= 4) {
            return "****";
        }
        return "****" + raw.substring(raw.length() - 4);
    }

    private int parsePositiveInt(String val, int fallback) {
        if (val == null || val.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(val.trim());
            return parsed > 0 ? parsed : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void validatePositiveDays(String field, Integer value) {
        if (value == null || value < 1) {
            throw new IllegalArgumentException(field + " must be at least 1 day");
        }
    }

    private IntegrationConfigResponse toIntegrationResponse(IntegrationConfig cfg) {
        return new IntegrationConfigResponse(
                cfg.getIntegrationType(),
                cfg.getProviderName(),
                cfg.isEnabled(),
                cfg.getEndpointUrl(),
                cfg.getMaskedApiKey(),
                cfg.getConfigJson(),
                cfg.getStatus(),
                cfg.getLastCheckedAt(),
                cfg.getUpdatedAt()
        );
    }
}
