package com.olp.controller;

import com.olp.entity.User;
import com.olp.service.AiQuotaAndByokService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.TestingAuthenticationToken;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class AiUsageControllerTest {

    @Test
    void endpointsDelegateToAiQuotaAndByokService() {
        AiQuotaAndByokService service = mock(AiQuotaAndByokService.class);
        AiUsageController controller = new AiUsageController(service);

        User student = new User("Asha", "asha@olp.test", "hash", "student");
        student.setId(15);
        TestingAuthenticationToken auth = new TestingAuthenticationToken(student, null, "ROLE_student");

        when(service.getUsageSummary(student)).thenReturn(Map.of("dailyLimit", 50_000L));
        ResponseEntity<Map<String, Object>> usageRes = controller.getMyUsage(auth);
        assertEquals(HttpStatus.OK, usageRes.getStatusCode());
        assertEquals(50_000L, usageRes.getBody().get("dailyLimit"));

        when(service.saveByokKey(student, "gemini", "AIzaSySecret1234"))
                .thenReturn(Map.of("provider", "gemini", "maskedKey", "****1234", "status", "SAVED"));
        ResponseEntity<Map<String, Object>> saveRes = controller.saveMyKey(
                auth, Map.of("provider", "gemini", "apiKey", "AIzaSySecret1234"));
        assertEquals(HttpStatus.OK, saveRes.getStatusCode());
        assertEquals("****1234", saveRes.getBody().get("maskedKey"));

        when(service.listByokKeys(student)).thenReturn(List.of(Map.of("provider", "gemini", "maskedKey", "****1234")));
        assertEquals(1, controller.listMyKeys(auth).getBody().size());

        controller.deleteMyKey(auth, "gemini");
        verify(service).deleteByokKey(student, "gemini");

        User admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(1);
        TestingAuthenticationToken adminAuth = new TestingAuthenticationToken(admin, null, "ROLE_admin");
        when(service.setQuotaOverride(admin, 15, 100_000L))
                .thenReturn(Map.of("userId", 15, "dailyTokenLimit", 100_000L, "status", "UPDATED"));
        ResponseEntity<Map<String, Object>> overrideRes = controller.overrideQuota(
                adminAuth, 15, Map.of("dailyTokenLimit", 100_000L));
        assertEquals(HttpStatus.OK, overrideRes.getStatusCode());
        assertEquals(100_000L, overrideRes.getBody().get("dailyTokenLimit"));
    }
}
