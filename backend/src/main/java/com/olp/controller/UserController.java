package com.olp.controller;

import com.olp.dto.AccountErasureRequest;
import com.olp.dto.SelfServiceDataExportResponse;
import com.olp.dto.UpdateProfileRequest;
import com.olp.dto.UserResponse;
import com.olp.entity.User;
import com.olp.service.UserDataComplianceService;
import com.olp.service.UserService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final UserDataComplianceService complianceService;

    @Autowired
    public UserController(
            UserService userService,
            @Autowired(required = false) UserDataComplianceService complianceService) {
        this.userService = userService;
        this.complianceService = complianceService;
    }

    public UserController(UserService userService) {
        this(userService, null);
    }

    // =========================================================================
    // DEVELOPER A: GET /api/users/profile
    // =========================================================================

    /**
     * GET /api/users/profile
     * Authenticated endpoint — requires valid Bearer token.
     * Developer A: Profile retrieval.
     */
    @GetMapping("/profile")
    public ResponseEntity<UserResponse> getProfile(Authentication authentication) {
        User currentUser = (User) authentication.getPrincipal();
        UserResponse response = userService.getProfile(currentUser);
        return ResponseEntity.ok(response);
    }

    // =========================================================================
    // DEVELOPER B: PUT /api/users/profile
    // =========================================================================

    /**
     * PUT /api/users/profile
     * Authenticated endpoint — requires valid Bearer token.
     * Developer B: Profile update & validation.
     */
    @PutMapping("/profile")
    public ResponseEntity<UserResponse> updateProfile(
            Authentication authentication,
            @Valid @RequestBody UpdateProfileRequest request) {
        User currentUser = (User) authentication.getPrincipal();
        UserResponse response = userService.updateProfile(currentUser, request);
        return ResponseEntity.ok(response);
    }

    /**
     * GET /api/users/me/export
     * Issue #315 / NFR-31: Export authenticated user's personal data (GDPR/DPDP portability).
     */
    @GetMapping("/me/export")
    public ResponseEntity<SelfServiceDataExportResponse> exportMyData(Authentication authentication) {
        if (complianceService == null) {
            throw new IllegalStateException("Data compliance service is unavailable");
        }
        User currentUser = (User) authentication.getPrincipal();
        return ResponseEntity.ok(complianceService.exportUserData(currentUser));
    }

    /**
     * DELETE /api/users/me
     * Issue #315 / NFR-31: Anonymize PII and revoke sessions (GDPR/DPDP right to erasure).
     */
    @DeleteMapping("/me")
    public ResponseEntity<Map<String, Object>> eraseMyAccount(
            Authentication authentication,
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @Valid @RequestBody AccountErasureRequest request) {
        if (complianceService == null) {
            throw new IllegalStateException("Data compliance service is unavailable");
        }
        User currentUser = (User) authentication.getPrincipal();
        return ResponseEntity.ok(complianceService.eraseUserAccount(currentUser, request.getPassword(), authHeader));
    }
}
