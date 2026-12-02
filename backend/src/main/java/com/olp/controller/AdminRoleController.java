package com.olp.controller;

import com.olp.dto.AdminRoleResponse;
import com.olp.dto.AssignAdminRoleRequest;
import com.olp.entity.User;
import com.olp.service.AdminRoleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * ADM-027 (FR-A04): REST controller for managing admin and sub-admin roles and permission sets.
 * Strictly restricted to full 'admin' accounts so sub-admins cannot escalate their own permissions.
 */
@RestController
@RequestMapping("/api/admin/roles")
@PreAuthorize("hasRole('admin')")
public class AdminRoleController {

    private final AdminRoleService adminRoleService;

    @Autowired
    public AdminRoleController(AdminRoleService adminRoleService) {
        this.adminRoleService = adminRoleService;
    }

    @GetMapping("/permissions")
    public ResponseEntity<List<String>> listAvailablePermissions() {
        return ResponseEntity.ok(adminRoleService.listAvailablePermissions());
    }

    @GetMapping("/users")
    public ResponseEntity<List<AdminRoleResponse>> listAdminUsers() {
        return ResponseEntity.ok(adminRoleService.listAdminUsers());
    }

    @GetMapping("/users/{userId}")
    public ResponseEntity<AdminRoleResponse> getUserRoleDetails(@PathVariable Integer userId) {
        return ResponseEntity.ok(adminRoleService.getUserRoleDetails(userId));
    }

    @PutMapping("/users/{userId}")
    public ResponseEntity<AdminRoleResponse> assignOrUpdateRole(
            @AuthenticationPrincipal User actor,
            @PathVariable Integer userId,
            @RequestBody AssignAdminRoleRequest request) {
        return ResponseEntity.ok(adminRoleService.assignOrUpdateRole(actor, userId, request));
    }

    @DeleteMapping("/users/{userId}")
    public ResponseEntity<AdminRoleResponse> revokeAdminRole(
            @AuthenticationPrincipal User actor,
            @PathVariable Integer userId,
            @RequestParam(defaultValue = "student") String fallbackRole) {
        return ResponseEntity.ok(adminRoleService.revokeAdminRole(actor, userId, fallbackRole));
    }
}
