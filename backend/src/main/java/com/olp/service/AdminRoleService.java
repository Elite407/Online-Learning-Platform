package com.olp.service;

import com.olp.dto.AdminRoleResponse;
import com.olp.dto.AssignAdminRoleRequest;
import com.olp.entity.AdminPermission;
import com.olp.entity.User;
import com.olp.entity.UserAdminPermission;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.UserAdminPermissionRepository;
import com.olp.repository.UserRepository;
import com.olp.security.UserSecurityIdentityCache;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * ADM-027 (FR-A04): Service for assigning and revoking admin/sub_admin roles
 * and managing granular sub-admin permission sets.
 */
@Service
public class AdminRoleService {

    private final UserRepository userRepository;
    private final UserAdminPermissionRepository permissionRepository;
    private final AdminAuditService adminAuditService;
    private final UserSecurityIdentityCache userCache;
    private final TokenBlacklistService tokenBlacklistService;

    @Autowired
    public AdminRoleService(UserRepository userRepository,
                            UserAdminPermissionRepository permissionRepository,
                            @Autowired(required = false) AdminAuditService adminAuditService,
                            @Autowired(required = false) UserSecurityIdentityCache userCache,
                            @Autowired(required = false) TokenBlacklistService tokenBlacklistService) {
        this.userRepository = userRepository;
        this.permissionRepository = permissionRepository;
        this.adminAuditService = adminAuditService;
        this.userCache = userCache;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    public List<String> listAvailablePermissions() {
        return Arrays.stream(AdminPermission.values())
                .map(Enum::name)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AdminRoleResponse> listAdminUsers() {
        return userRepository.findAll().stream()
                .filter(u -> !u.isDeleted() && ("admin".equalsIgnoreCase(u.getRole()) || "sub_admin".equalsIgnoreCase(u.getRole())))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminRoleResponse getUserRoleDetails(Integer userId) {
        User user = findActiveNonDeletedUser(userId);
        return toResponse(user);
    }

    @Transactional
    public AdminRoleResponse assignOrUpdateRole(User actor, Integer targetUserId, AssignAdminRoleRequest request) {
        if (request == null || request.getRole() == null || request.getRole().isBlank()) {
            throw new IllegalArgumentException("Target role ('admin' or 'sub_admin') is required");
        }
        String targetRole = request.getRole().trim().toLowerCase(Locale.ROOT);
        if (!"admin".equals(targetRole) && !"sub_admin".equals(targetRole)) {
            throw new IllegalArgumentException("Role must be 'admin' or 'sub_admin'");
        }

        User target = findActiveNonDeletedUser(targetUserId);
        if (!"active".equalsIgnoreCase(target.getAccountStatus())) {
            throw new IllegalArgumentException("Only active accounts can be assigned administrative roles");
        }

        String prevRole = target.getRole();
        if (actor != null && actor.getId().equals(target.getId())
                && "admin".equalsIgnoreCase(prevRole) && !"admin".equals(targetRole)) {
            throw new IllegalArgumentException("Administrators cannot demote their own account");
        }

        if ("admin".equalsIgnoreCase(prevRole) && !"admin".equals(targetRole)) {
            ensureAnotherActiveAdminExists(target.getId());
        }

        List<String> resolvedPermissions = List.of();
        if ("sub_admin".equals(targetRole)) {
            if (request.getPermissions() == null || request.getPermissions().isEmpty()) {
                throw new IllegalArgumentException("At least one permission must be specified for sub_admin role");
            }
            Set<String> uniquePerms = new LinkedHashSet<>();
            for (String raw : request.getPermissions()) {
                uniquePerms.add(AdminPermission.fromString(raw).name());
            }
            resolvedPermissions = new ArrayList<>(uniquePerms);
        } else {
            resolvedPermissions = listAvailablePermissions();
        }

        String prevPerms = permissionRepository.findByUserId(target.getId()).stream()
                .map(UserAdminPermission::getPermission)
                .collect(Collectors.joining(","));

        target.setRole(targetRole);
        userRepository.save(target);

        permissionRepository.deleteByUserId(target.getId());
        if ("sub_admin".equals(targetRole)) {
            List<UserAdminPermission> entities = resolvedPermissions.stream()
                    .map(p -> new UserAdminPermission(target, p, actor))
                    .toList();
            permissionRepository.saveAll(entities);
        }

        if (userCache != null) {
            userCache.invalidate(target.getId());
        }
        if (tokenBlacklistService != null && !prevRole.equalsIgnoreCase(targetRole)) {
            tokenBlacklistService.revokeAllUserTokens(target.getId());
        }

        if (adminAuditService != null) {
            adminAuditService.recordLog(
                    actor,
                    "ADMIN_ROLE_ASSIGNED",
                    "USER",
                    String.valueOf(target.getId()),
                    target.getName(),
                    "Assigned role '" + targetRole + "' with permissions: " + String.join(",", resolvedPermissions),
                    "role=" + prevRole + (prevPerms.isEmpty() ? "" : ", perms=" + prevPerms),
                    "role=" + targetRole + ", perms=" + String.join(",", resolvedPermissions),
                    null
            );
        }

        return new AdminRoleResponse(
                target.getId(),
                target.getName(),
                target.getEmail(),
                target.getRole(),
                target.getAccountStatus(),
                resolvedPermissions,
                LocalDateTime.now()
        );
    }

    @Transactional
    public AdminRoleResponse revokeAdminRole(User actor, Integer targetUserId, String fallbackRole) {
        String resolvedFallback = (fallbackRole != null && !fallbackRole.isBlank())
                ? fallbackRole.trim().toLowerCase(Locale.ROOT)
                : "student";
        if (!"student".equals(resolvedFallback) && !"instructor".equals(resolvedFallback)) {
            throw new IllegalArgumentException("Fallback role after revocation must be 'student' or 'instructor'");
        }

        User target = findActiveNonDeletedUser(targetUserId);
        String prevRole = target.getRole();
        if (!"admin".equalsIgnoreCase(prevRole) && !"sub_admin".equalsIgnoreCase(prevRole)) {
            throw new IllegalArgumentException("User does not hold an admin or sub_admin role");
        }
        if (actor != null && actor.getId().equals(target.getId())) {
            throw new IllegalArgumentException("Administrators cannot revoke their own administrative role");
        }
        if ("admin".equalsIgnoreCase(prevRole)) {
            ensureAnotherActiveAdminExists(target.getId());
        }

        target.setRole(resolvedFallback);
        userRepository.save(target);
        permissionRepository.deleteByUserId(target.getId());

        if (userCache != null) {
            userCache.invalidate(target.getId());
        }
        if (tokenBlacklistService != null) {
            tokenBlacklistService.revokeAllUserTokens(target.getId());
        }

        if (adminAuditService != null) {
            adminAuditService.recordLog(
                    actor,
                    "ADMIN_ROLE_REVOKED",
                    "USER",
                    String.valueOf(target.getId()),
                    target.getName(),
                    "Revoked '" + prevRole + "' role; reverted to '" + resolvedFallback + "'",
                    "role=" + prevRole,
                    "role=" + resolvedFallback,
                    null
            );
        }

        return new AdminRoleResponse(
                target.getId(),
                target.getName(),
                target.getEmail(),
                target.getRole(),
                target.getAccountStatus(),
                List.of(),
                LocalDateTime.now()
        );
    }

    private User findActiveNonDeletedUser(Integer userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        if (user.isDeleted() || "deleted".equalsIgnoreCase(user.getAccountStatus())) {
            throw new IllegalArgumentException("Cannot manage roles for a deleted user account");
        }
        return user;
    }

    private void ensureAnotherActiveAdminExists(Integer excludingUserId) {
        long otherActiveAdmins = userRepository.findAll().stream()
                .filter(u -> !u.getId().equals(excludingUserId))
                .filter(u -> !u.isDeleted() && "active".equalsIgnoreCase(u.getAccountStatus()))
                .filter(u -> "admin".equalsIgnoreCase(u.getRole()))
                .count();
        if (otherActiveAdmins == 0) {
            throw new IllegalArgumentException("Cannot demote or revoke the last active platform administrator");
        }
    }

    private AdminRoleResponse toResponse(User user) {
        List<String> perms;
        if ("admin".equalsIgnoreCase(user.getRole())) {
            perms = listAvailablePermissions();
        } else if ("sub_admin".equalsIgnoreCase(user.getRole())) {
            perms = permissionRepository.findByUserId(user.getId()).stream()
                    .map(UserAdminPermission::getPermission)
                    .toList();
        } else {
            perms = List.of();
        }
        return new AdminRoleResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getAccountStatus(),
                perms,
                LocalDateTime.now()
        );
    }
}
