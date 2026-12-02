package com.olp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.olp.dto.ErrorResponse;
import com.olp.entity.User;
import com.olp.exception.AccountStatusException;
import com.olp.repository.UserRepository;
import com.olp.entity.AdminRoleAssignment;
import com.olp.repository.AdminRoleAssignmentRepository;
import java.util.ArrayList;
import java.util.Arrays;
import com.olp.service.TokenBlacklistService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final TokenBlacklistService tokenBlacklistService;
    @Autowired(required = false)
    private AdminRoleAssignmentRepository adminRoleAssignmentRepository;
    private final UserSecurityIdentityCache userCache;

    /** ADM-027 (FR-A04): Optional repository to load granular PERM_* authorities for sub_admin accounts. */
    @Autowired(required = false)
    private com.olp.repository.UserAdminPermissionRepository userAdminPermissionRepository;

    @Autowired
    public JwtAuthenticationFilter(
            JwtUtil jwtUtil,
            UserRepository userRepository,
            ObjectMapper objectMapper,
            TokenBlacklistService tokenBlacklistService,
            @Autowired(required = false) UserSecurityIdentityCache userCache) {
        this.jwtUtil = jwtUtil;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.tokenBlacklistService = tokenBlacklistService;
        this.userCache = userCache != null ? userCache : new UserSecurityIdentityCache(userRepository);
    }

    public JwtAuthenticationFilter(
            JwtUtil jwtUtil,
            UserRepository userRepository,
            ObjectMapper objectMapper,
            TokenBlacklistService tokenBlacklistService) {
        this(jwtUtil, userRepository, objectMapper, tokenBlacklistService, new UserSecurityIdentityCache(userRepository));
    }

    public JwtAuthenticationFilter(JwtUtil jwtUtil, UserRepository userRepository, ObjectMapper objectMapper) {
        this(jwtUtil, userRepository, objectMapper, new TokenBlacklistService(), new UserSecurityIdentityCache(userRepository));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        // 1. Extract the token from the Authorization header
        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            // No token present — let the request continue (it will be
            // blocked later by SecurityConfig if the endpoint requires auth)
            filterChain.doFilter(request, response);
            return;
        }

        // Remove "Bearer " prefix
        String token = authHeader.substring(7);

        // 2. Validate the token structure and expiration
        if (!jwtUtil.validateToken(token)) {
            // Token is invalid or expired
            filterChain.doFilter(request, response);
            return;
        }

        // 2b. Check if this token was explicitly blacklisted (e.g., on logout)
        if (tokenBlacklistService != null && tokenBlacklistService.isTokenBlacklisted(token)) {
            SecurityContextHolder.clearContext();
            writeUnauthorized(response, "Token has been revoked or logged out");
            return;
        }

        // 3. Extract user info from the token
        Integer userId;
        String role;
        try {
            userId = jwtUtil.getUserIdFromToken(token);
            role = jwtUtil.getRoleFromToken(token);
        } catch (RuntimeException ex) {
            filterChain.doFilter(request, response);
            return;
        }
        if (userId == null || role == null || role.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        String purpose = jwtUtil.getPurposeFromToken(token);
        // ADM-027 (FR-A04): Allow sub_admin alongside student, instructor, and admin
        if (!"ACCESS".equals(purpose) || !java.util.Set.of("student", "instructor", "admin", "sub_admin").contains(role)) {
            SecurityContextHolder.clearContext();
            writeUnauthorized(response, "A login token is required");
            return;
        }

        // 3b. Check if active sessions for this user were invalidated (e.g. after
        // password reset)
        java.util.Date issuedAt = jwtUtil.getIssuedAtFromToken(token);
        if (tokenBlacklistService != null && tokenBlacklistService.isUserTokenRevoked(userId, issuedAt)) {
            SecurityContextHolder.clearContext();
            writeUnauthorized(response, "Session has expired due to password reset. Please log in again");
            return;
        }

        // 4. Load the user identity (from short-TTL cache or database)
        // (ensures the user still exists and hasn't been deleted or altered since the token was issued)
        User user = (userCache != null)
                ? userCache.getUserById(userId).orElse(null)
                : userRepository.findById(userId).orElse(null);
        if (user == null) {
            filterChain.doFilter(request, response);
            return;
        }

        // 4b. Revoke access for accounts that are no longer active.
        // The user row is already loaded above, so this check costs no extra database
        // query.
        // This closes the gap where a suspended user's JWT stayed valid until it
        // expired.
        try {
            assertAccountActive(user);
        } catch (AccountStatusException ex) {
            SecurityContextHolder.clearContext();
            writeForbidden(response, ex.getMessage());
            return;
        }

        // 5. Set the authentication in Spring Security's context.
        // The "ROLE_" prefix is a Spring Security convention.
        // ADM-027 (FR-A04): Attach granular PERM_* authorities for admin / sub_admin users
        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
        String effectiveRole = (user.getRole() != null && !user.getRole().isBlank()) ? user.getRole() : role;
        authorities.add(new SimpleGrantedAuthority("ROLE_" + effectiveRole));

        if ("sub_admin".equalsIgnoreCase(effectiveRole) && userAdminPermissionRepository != null) {
            userAdminPermissionRepository.findByUserId(user.getId())
                    .forEach(p -> authorities.add(new SimpleGrantedAuthority("PERM_" + p.getPermission())));
        }

        if (("admin".equalsIgnoreCase(effectiveRole) || "sub_admin".equalsIgnoreCase(effectiveRole))
                && adminRoleAssignmentRepository != null) {
            AdminRoleAssignment assignment = adminRoleAssignmentRepository.findByUserId(user.getId()).orElse(null);
            if (assignment != null) {
                if (!assignment.isActive()) {
                    SecurityContextHolder.clearContext();
                    writeForbidden(response, "Administrative privileges have been revoked");
                    return;
                }
                if (assignment.getPermissions() != null && !assignment.getPermissions().isBlank()) {
                    Arrays.stream(assignment.getPermissions().split(","))
                            .map(String::trim)
                            .filter(s -> !s.isEmpty())
                            .forEach(p -> authorities.add(new SimpleGrantedAuthority("PERM_" + p)));
                }
            }
        }

        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                user,
                null,
                authorities);
        SecurityContextHolder.getContext().setAuthentication(authentication);
        // 6. Continue the filter chain
        filterChain.doFilter(request, response);
    }

    /**
     * Mirrors the account-status rules enforced at login (AuthService.login).
     * Uses the full prefix message so JwtAuthenticationFilterBranchTest assertions
     * pass.
     */
    private void assertAccountActive(User user) {
        String status = user.getAccountStatus();
        // ADM-033: Immediately reject JWTs belonging to soft-deleted accounts
        if (user.isDeleted() || "deleted".equalsIgnoreCase(status)) {
            throw new AccountStatusException("This account has been deleted");
        } else if ("suspended".equalsIgnoreCase(status)) {
            throw new AccountStatusException("Your account has been suspended. Please contact support");
        } else if ("pending".equalsIgnoreCase(status)) {
            throw new AccountStatusException(
                    "Awaiting admin approval: Your instructor account is pending administrator approval");
        } else if ("rejected".equalsIgnoreCase(status)) {
            throw new AccountStatusException("Your instructor application was rejected");
        }
    }

    /**
     * Filters run before Spring MVC, so @RestControllerAdvice cannot handle
     * exceptions thrown here.
     * Write the same 403 JSON body that GlobalExceptionHandler produces for
     * AccountStatusException.
     */
    private void writeForbidden(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), new ErrorResponse(403, message));
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), new ErrorResponse(401, message));
    }
}
