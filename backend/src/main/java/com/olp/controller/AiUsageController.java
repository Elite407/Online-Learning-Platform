package com.olp.controller;

import com.olp.entity.User;
import com.olp.service.AiQuotaAndByokService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST endpoints for AI token usage quotas and encrypted BYOK key management (Issue #313).
 */
@RestController
@RequestMapping("/api")
public class AiUsageController {

    private final AiQuotaAndByokService aiQuotaAndByokService;

    public AiUsageController(AiQuotaAndByokService aiQuotaAndByokService) {
        this.aiQuotaAndByokService = aiQuotaAndByokService;
    }

    @GetMapping("/ai/usage/me")
    public ResponseEntity<Map<String, Object>> getMyUsage(Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(aiQuotaAndByokService.getUsageSummary(user));
    }

    @GetMapping("/ai/byok")
    public ResponseEntity<List<Map<String, Object>>> listMyKeys(Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(aiQuotaAndByokService.listByokKeys(user));
    }

    @PutMapping("/ai/byok")
    public ResponseEntity<Map<String, Object>> saveMyKey(
            Authentication authentication,
            @RequestBody Map<String, String> body) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(aiQuotaAndByokService.saveByokKey(
                user, body.get("provider"), body.get("apiKey")));
    }

    @DeleteMapping("/ai/byok")
    public ResponseEntity<Map<String, String>> deleteMyKey(
            Authentication authentication,
            @RequestParam(defaultValue = "gemini") String provider) {
        User user = (User) authentication.getPrincipal();
        aiQuotaAndByokService.deleteByokKey(user, provider);
        return ResponseEntity.ok(Map.of("status", "DELETED", "provider", provider));
    }

    @PutMapping("/admin/ai/quotas/{userId}")
    @PreAuthorize("hasRole('admin')")
    public ResponseEntity<Map<String, Object>> overrideQuota(
            Authentication authentication,
            @PathVariable Integer userId,
            @RequestBody Map<String, Long> body) {
        User admin = (User) authentication.getPrincipal();
        Long limit = body.get("dailyTokenLimit");
        if (limit == null) {
            throw new IllegalArgumentException("dailyTokenLimit is required");
        }
        return ResponseEntity.ok(aiQuotaAndByokService.setQuotaOverride(admin, userId, limit));
    }
}
