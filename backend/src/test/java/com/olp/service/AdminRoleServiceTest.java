package com.olp.service;

import com.olp.dto.AdminRoleResponse;
import com.olp.dto.AssignAdminRoleRequest;
import com.olp.entity.User;
import com.olp.entity.UserAdminPermission;
import com.olp.repository.UserAdminPermissionRepository;
import com.olp.repository.UserRepository;
import com.olp.security.UserSecurityIdentityCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminRoleServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private UserAdminPermissionRepository permissionRepository;
    @Mock private AdminAuditService adminAuditService;
    @Mock private UserSecurityIdentityCache userCache;
    @Mock private TokenBlacklistService tokenBlacklistService;

    private AdminRoleService adminRoleService;
    private User superAdmin;
    private User otherAdmin;
    private User studentUser;

    @BeforeEach
    void setUp() {
        adminRoleService = new AdminRoleService(
                userRepository, permissionRepository, adminAuditService, userCache, tokenBlacklistService);
        superAdmin = new User("Super Admin", "super@olp.com", "hash", "admin", "active");
        superAdmin.setId(1);
        otherAdmin = new User("Backup Admin", "backup@olp.com", "hash", "admin", "active");
        otherAdmin.setId(2);
        studentUser = new User("Alice", "alice@olp.com", "hash", "student", "active");
        studentUser.setId(10);
    }

    @Test
    void assignSubAdminRole_Success() {
        when(userRepository.findById(10)).thenReturn(Optional.of(studentUser));
        when(permissionRepository.findByUserId(10)).thenReturn(List.of());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AssignAdminRoleRequest req = new AssignAdminRoleRequest("sub_admin", List.of("MANAGE_USERS", "MODERATE_CONTENT"));
        AdminRoleResponse res = adminRoleService.assignOrUpdateRole(superAdmin, 10, req);

        assertEquals("sub_admin", res.getRole());
        assertEquals(List.of("MANAGE_USERS", "MODERATE_CONTENT"), res.getPermissions());
        verify(permissionRepository).deleteByUserId(10);
        verify(permissionRepository).saveAll(anyList());
        verify(userCache).invalidate(10);
        verify(tokenBlacklistService).revokeAllUserTokens(10);
    }

    @Test
    void assignSubAdminRole_EmptyPermissions_Throws() {
        when(userRepository.findById(10)).thenReturn(Optional.of(studentUser));

        AssignAdminRoleRequest req = new AssignAdminRoleRequest("sub_admin", List.of());
        assertThrows(IllegalArgumentException.class,
                () -> adminRoleService.assignOrUpdateRole(superAdmin, 10, req));
    }

    @Test
    void assignRole_SelfDemotion_Throws() {
        when(userRepository.findById(1)).thenReturn(Optional.of(superAdmin));

        AssignAdminRoleRequest req = new AssignAdminRoleRequest("sub_admin", List.of("MANAGE_USERS"));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminRoleService.assignOrUpdateRole(superAdmin, 1, req));
        assertTrue(ex.getMessage().contains("demote their own account"));
    }

    @Test
    void revokeAdminRole_LastAdmin_Throws() {
        when(userRepository.findById(2)).thenReturn(Optional.of(otherAdmin));
        when(userRepository.findAll()).thenReturn(List.of(otherAdmin, studentUser));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminRoleService.revokeAdminRole(superAdmin, 2, "student"));
        assertTrue(ex.getMessage().contains("last active platform administrator"));
    }

    @Test
    void revokeSubAdminRole_Success() {
        User subAdmin = new User("Mod", "mod@olp.com", "hash", "sub_admin", "active");
        subAdmin.setId(15);
        when(userRepository.findById(15)).thenReturn(Optional.of(subAdmin));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminRoleResponse res = adminRoleService.revokeAdminRole(superAdmin, 15, "instructor");
        assertEquals("instructor", res.getRole());
        assertTrue(res.getPermissions().isEmpty());
        verify(permissionRepository).deleteByUserId(15);
        verify(tokenBlacklistService).revokeAllUserTokens(15);
    }
}
