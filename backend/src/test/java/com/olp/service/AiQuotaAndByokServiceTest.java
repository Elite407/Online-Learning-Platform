package com.olp.service;

import com.olp.entity.AiUserApiKey;
import com.olp.entity.User;
import com.olp.repository.AiTokenUsageRepository;
import com.olp.repository.AiUserApiKeyRepository;
import com.olp.repository.AiUserQuotaOverrideRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AiQuotaAndByokServiceTest {

    private AiTokenUsageRepository usageRepository;
    private AiUserApiKeyRepository keyRepository;
    private AiUserQuotaOverrideRepository overrideRepository;
    private AesGcmCryptoService cryptoService;
    private AiQuotaAndByokService service;
    private User student;

    @BeforeEach
    void setUp() {
        usageRepository = mock(AiTokenUsageRepository.class);
        keyRepository = mock(AiUserApiKeyRepository.class);
        overrideRepository = mock(AiUserQuotaOverrideRepository.class);
        cryptoService = new AesGcmCryptoService("test-secret-for-byok-unit-tests");
        service = new AiQuotaAndByokService(usageRepository, keyRepository, overrideRepository, cryptoService);

        student = new User("Asha", "asha@olp.test", "hash", "student");
        student.setId(15);
    }

    @Test
    void saveAndResolveByok_encryptsAtRestAndMasksResponse() {
        when(keyRepository.findByUserIdAndProvider(15, "gemini")).thenReturn(Optional.empty());
        when(keyRepository.save(any(AiUserApiKey.class))).thenAnswer(inv -> {
            AiUserApiKey saved = inv.getArgument(0);
            when(keyRepository.findByUserIdAndProvider(15, "gemini")).thenReturn(Optional.of(saved));
            return saved;
        });

        Map<String, Object> savedResp = service.saveByokKey(student, "gemini", "AIzaSyTestSecretKey9876");
        assertEquals("****9876", savedResp.get("maskedKey"));

        Optional<String> resolved = service.authorizeAndResolveByok(student, "gemini");
        assertTrue(resolved.isPresent());
        assertEquals("AIzaSyTestSecretKey9876", resolved.get());
    }

    @Test
    void authorizeAndResolveByok_throws429WhenQuotaExceededWithoutByok() {
        when(keyRepository.findByUserIdAndProvider(15, "gemini")).thenReturn(Optional.empty());
        when(overrideRepository.findById(15)).thenReturn(Optional.empty());
        when(usageRepository.sumPlatformTokensSince(eq(15), any())).thenReturn(60_000L);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.authorizeAndResolveByok(student, "gemini"));
        assertEquals(429, ex.getStatusCode().value());
    }
}
