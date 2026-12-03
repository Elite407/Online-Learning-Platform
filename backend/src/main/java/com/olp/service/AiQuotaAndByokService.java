package com.olp.service;

import com.olp.entity.AiTokenUsage;
import com.olp.entity.AiUserApiKey;
import com.olp.entity.AiUserQuotaOverride;
import com.olp.entity.User;
import com.olp.repository.AiTokenUsageRepository;
import com.olp.repository.AiUserApiKeyRepository;
import com.olp.repository.AiUserQuotaOverrideRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Enforces daily AI token quotas per role, manages AES-GCM encrypted BYOK keys,
 * and logs prompt/completion token consumption (Issue #313).
 */
@Service
public class AiQuotaAndByokService {

    private final AiTokenUsageRepository usageRepository;
    private final AiUserApiKeyRepository keyRepository;
    private final AiUserQuotaOverrideRepository quotaOverrideRepository;
    private final AesGcmCryptoService cryptoService;

    @Value("${app.ai.quota.student-daily-tokens:50000}")
    private long studentDailyTokens = 50_000L;

    @Value("${app.ai.quota.instructor-daily-tokens:200000}")
    private long instructorDailyTokens = 200_000L;

    @Value("${app.ai.quota.admin-daily-tokens:500000}")
    private long adminDailyTokens = 500_000L;

    public AiQuotaAndByokService(
            AiTokenUsageRepository usageRepository,
            AiUserApiKeyRepository keyRepository,
            AiUserQuotaOverrideRepository quotaOverrideRepository,
            AesGcmCryptoService cryptoService) {
        this.usageRepository = usageRepository;
        this.keyRepository = keyRepository;
        this.quotaOverrideRepository = quotaOverrideRepository;
        this.cryptoService = cryptoService;
    }

    public long resolveDailyQuota(User user) {
        if (user != null && user.getId() != null) {
            Optional<AiUserQuotaOverride> override = quotaOverrideRepository.findById(user.getId());
            if (override.isPresent()) {
                return override.get().getDailyTokenLimit();
            }
        }
        String role = user != null && user.getRole() != null ? user.getRole().toLowerCase(Locale.ROOT) : "student";
        return switch (role) {
            case "admin" -> adminDailyTokens;
            case "instructor" -> instructorDailyTokens;
            default -> studentDailyTokens;
        };
    }

    /**
     * Checks daily quota unless user has a BYOK key for the provider.
     * Returns decrypted BYOK key if configured, or empty if using platform key.
     */
    @Transactional(readOnly = true)
    public Optional<String> authorizeAndResolveByok(User user, String provider) {
        String normalizedProvider = normalizeProvider(provider);
        Optional<AiUserApiKey> byok = keyRepository.findByUserIdAndProvider(user.getId(), normalizedProvider);
        if (byok.isPresent()) {
            return Optional.of(cryptoService.decrypt(byok.get().getEncryptedApiKey()));
        }

        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();
        long usedToday = usageRepository.sumPlatformTokensSince(user.getId(), startOfDay);
        long limit = resolveDailyQuota(user);
        if (usedToday >= limit) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Daily AI token quota exceeded (" + usedToday + "/" + limit + "). Configure a personal BYOK key or retry tomorrow.");
        }
        return Optional.empty();
    }

    @Transactional
    public void recordUsage(Integer userId, String feature, String provider, int promptTokens, int completionTokens, boolean usedByok) {
        AiTokenUsage usage = new AiTokenUsage();
        usage.setUserId(userId);
        usage.setFeature(feature != null ? feature : "AI_QUERY");
        usage.setProvider(normalizeProvider(provider));
        usage.setPromptTokens(Math.max(0, promptTokens));
        usage.setCompletionTokens(Math.max(0, completionTokens));
        usage.setUsedByok(usedByok);
        usageRepository.save(usage);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getUsageSummary(User user) {
        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();
        long platformUsed = usageRepository.sumPlatformTokensSince(user.getId(), startOfDay);
        long totalUsed = usageRepository.sumAllTokensSince(user.getId(), startOfDay);
        long dailyLimit = resolveDailyQuota(user);
        return Map.of(
                "userId", user.getId(),
                "dailyLimit", dailyLimit,
                "platformTokensUsedToday", platformUsed,
                "totalTokensUsedToday", totalUsed,
                "remainingPlatformTokens", Math.max(0L, dailyLimit - platformUsed)
        );
    }

    @Transactional
    public Map<String, Object> saveByokKey(User user, String provider, String rawApiKey) {
        if (rawApiKey == null || rawApiKey.trim().length() < 8) {
            throw new IllegalArgumentException("API key is too short or invalid");
        }
        String normalizedProvider = normalizeProvider(provider);
        String trimmed = rawApiKey.trim();
        String lastFour = trimmed.substring(trimmed.length() - 4);

        AiUserApiKey entity = keyRepository.findByUserIdAndProvider(user.getId(), normalizedProvider)
                .orElseGet(AiUserApiKey::new);
        entity.setUserId(user.getId());
        entity.setProvider(normalizedProvider);
        entity.setEncryptedApiKey(cryptoService.encrypt(trimmed));
        entity.setKeyLastFour(lastFour);
        entity.setUpdatedAt(LocalDateTime.now());
        keyRepository.save(entity);

        return Map.of(
                "provider", normalizedProvider,
                "maskedKey", "****" + lastFour,
                "status", "SAVED"
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listByokKeys(User user) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (AiUserApiKey k : keyRepository.findByUserId(user.getId())) {
            result.add(Map.of(
                    "provider", k.getProvider(),
                    "maskedKey", "****" + k.getKeyLastFour(),
                    "updatedAt", k.getUpdatedAt()
            ));
        }
        return result;
    }

    @Transactional
    public void deleteByokKey(User user, String provider) {
        keyRepository.deleteByUserIdAndProvider(user.getId(), normalizeProvider(provider));
    }

    @Transactional
    public Map<String, Object> setQuotaOverride(User admin, Integer targetUserId, long dailyTokenLimit) {
        if (dailyTokenLimit < 0) {
            throw new IllegalArgumentException("Daily token limit must be non-negative");
        }
        AiUserQuotaOverride override = quotaOverrideRepository.findById(targetUserId).orElseGet(AiUserQuotaOverride::new);
        override.setUserId(targetUserId);
        override.setDailyTokenLimit(dailyTokenLimit);
        override.setUpdatedBy(admin.getId());
        override.setUpdatedAt(LocalDateTime.now());
        quotaOverrideRepository.save(override);
        return Map.of("userId", targetUserId, "dailyTokenLimit", dailyTokenLimit, "status", "UPDATED");
    }

    private String normalizeProvider(String provider) {
        return (provider == null || provider.isBlank()) ? "gemini" : provider.trim().toLowerCase(Locale.ROOT);
    }
}
