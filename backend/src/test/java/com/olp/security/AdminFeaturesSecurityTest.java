package com.olp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.olp.controller.*;
import com.olp.dto.*;
import com.olp.entity.AdminRoleAssignment;
import com.olp.entity.CourseInstructorRole;
import com.olp.entity.User;
import com.olp.exception.GlobalExceptionHandler;
import com.olp.repository.AdminRoleAssignmentRepository;
import com.olp.repository.InstructorProfileRepository;
import com.olp.repository.UserRepository;
import com.olp.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 100% self-contained HTTP + Spring Security MockMvc suite for ADM-016, ADM-027,
 * and all AdminController / AdminAuditController endpoints across the 14 features.
 */
@SpringJUnitConfig(AdminFeaturesSecurityTest.TestConfig.class)
@WebAppConfiguration
@TestPropertySource(properties = {
        "app.jwt.secret=unit-test-secret-key-that-is-at-least-32-bytes-long!!",
        "app.jwt.expiration-ms=3600000",
        "app.cors.allowed-origins="
})
class AdminFeaturesSecurityTest {

    private static final String TEST_SECRET = "unit-test-secret-key-that-is-at-least-32-bytes-long!!";

    @Autowired private WebApplicationContext wac;
    @Autowired private UserRepository userRepository;
    @Autowired private AdminRoleAssignmentRepository adminRoleAssignmentRepository;
    @Autowired private AdminService adminService;
    @Autowired private AdminAuditService adminAuditService;
    @Autowired private PaymentService paymentService;
    @Autowired private CouponService couponService;
    @Autowired private InstructorPayoutService payoutService;
    @Autowired private TokenBlacklistService tokenBlacklistService;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;
    private User adminUser;
    private User subAdminUser;
    private User studentUser;

    @BeforeEach
    void setUp() {
        tokenBlacklistService.clear();
        reset(userRepository, adminRoleAssignmentRepository, adminService, adminAuditService,
                paymentService, couponService, payoutService);

        mockMvc = MockMvcBuilders.webAppContextSetup(wac).apply(springSecurity()).build();

        adminUser = new User("Admin", "admin@olp.com", passwordEncoder.encode("AdminPass123!"), "admin", "active");
        adminUser.setId(1);

        subAdminUser = new User("Sub Admin", "sub@olp.com", passwordEncoder.encode("SubPass123!"), "sub_admin", "active");
        subAdminUser.setId(2);

        studentUser = new User("Student", "student@olp.com", passwordEncoder.encode("StudPass123!"), "student", "active");
        studentUser.setId(3);

        when(userRepository.findByEmail("admin@olp.com")).thenReturn(Optional.of(adminUser));
        when(userRepository.findById(1)).thenReturn(Optional.of(adminUser));
        when(userRepository.findById(2)).thenReturn(Optional.of(subAdminUser));
        when(userRepository.findById(3)).thenReturn(Optional.of(studentUser));

        AdminUserResponse userRes = new AdminUserResponse(10, "Bob", "bob@olp.com", "student", "active", LocalDateTime.now());
        AdminCourseResponse courseRes = new AdminCourseResponse(10, "Java", "Desc", 4, "Inst", "inst@olp.com", "archived", null, LocalDateTime.now());
        CourseInstructorResponse ciRes = new CourseInstructorResponse(4, "Inst", "inst@olp.com", CourseInstructorRole.CO_INSTRUCTOR, null, null, null, null, LocalDateTime.now());
        AdminRoleAssignmentResponse roleRes = new AdminRoleAssignmentResponse(1, 2, "Sub Admin", "sub@olp.com", "sub_admin", "SUB_ADMIN", Set.of("ANALYTICS_VIEW"), true, LocalDateTime.now());

        when(adminService.getUsers(any(), any(), any(), anyInt(), anyInt(), anyString(), anyString()))
                .thenReturn(new PageResponse<>(List.of(), 0, 10, 0, 0, true));
        when(adminService.createUser(any())).thenReturn(userRes);
        when(adminService.updateUser(eq(10), any())).thenReturn(userRes);
        when(adminService.triggerPasswordReset(10)).thenReturn(new ApiResponse(true, "Reset sent"));
        when(adminService.archiveCourse(10)).thenReturn(courseRes);
        when(adminService.assignCourseInstructor(eq(10), any())).thenReturn(ciRes);
        when(adminService.getDashboardStats()).thenReturn(
                new AdminDashboardStatsResponse(10L, Map.of("student", 10L), 2L, 2L, Map.of("PUBLISHED", 2L), 5L, true, new BigDecimal("100.00")));
        when(adminService.getInstructorPerformance(anyString(), anyString())).thenReturn(List.of());
        when(adminService.getAdminRoleAssignments()).thenReturn(List.of(roleRes));
        when(adminService.assignAdminRole(any(), any())).thenReturn(roleRes);
        when(adminService.revokeAdminRole(2)).thenReturn(roleRes);
        when(adminAuditService.getAuditLogs(any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), anyString(), anyString()))
                .thenReturn(new PageResponse<>(List.of(), 0, 10, 0, 0, true));
        when(paymentService.getAllTransactions(any())).thenReturn(List.of());
        when(paymentService.transactionsPage(any(), anyInt(), anyInt())).thenReturn(Map.of("content", List.of()));
        when(couponService.getAllCoupons(any())).thenReturn(List.of());
        when(payoutService.getAllEarningsForAdmin(any())).thenReturn(List.of());
    }

    // ADM-016 + all Admin HTTP endpoints
    @Test
    void adm016_adminLoginLogoutExpiryNonAdmin403AndAllNewAdminEndpoints() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@olp.com\",\"password\":\"AdminPass123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("admin"))
                .andReturn();

        String adminToken = new ObjectMapper().readTree(loginResult.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(get("/api/admin/audit-logs").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bob\",\"email\":\"bob@olp.com\",\"role\":\"student\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/admin/users/10").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bob 2\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/users/10/password-reset").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(put("/api/admin/courses/10/archive").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/courses/10/instructors").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"instructorId\":4,\"role\":\"CO_INSTRUCTOR\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(delete("/api/admin/courses/10/instructors/4").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/dashboard/stats").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/dashboard/instructors").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/roles/assign").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":2,\"adminRole\":\"SUB_ADMIN\",\"permissions\":[\"ANALYTICS_VIEW\"]}"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/admin/roles/2").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());

        String studentToken = jwtUtil.generateToken(3, "student");
        for (String url : List.of(
                "/api/admin/users",
                "/api/admin/audit-logs",
                "/api/admin/dashboard/stats",
                "/api/admin/dashboard/instructors",
                "/api/admin/roles",
                "/api/payments/admin/all",
                "/api/payments/admin/transactions",
                "/api/payments/coupons/admin/all",
                "/api/payments/instructor/admin/all")) {
            mockMvc.perform(get(url).header("Authorization", "Bearer " + studentToken))
                    .andExpect(status().isForbidden());
        }

        String expiredToken = new JwtUtil(TEST_SECRET, -1000L).generateToken(1, "admin");
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isUnauthorized());
    }

    // ADM-027: Sub-admin permission enforcement and immediate revocation
    @Test
    void adm027_subAdminPermissionsEnforcedAndRevocationTakesEffectImmediately() throws Exception {
        AdminRoleAssignment assignment = new AdminRoleAssignment(subAdminUser, "SUB_ADMIN", "ANALYTICS_VIEW,AUDIT_VIEW", adminUser);
        when(adminRoleAssignmentRepository.findByUserId(2)).thenReturn(Optional.of(assignment));

        String subAdminToken = jwtUtil.generateToken(2, "sub_admin");

        mockMvc.perform(get("/api/admin/dashboard/stats").header("Authorization", "Bearer " + subAdminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/dashboard/instructors").header("Authorization", "Bearer " + subAdminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/audit-logs").header("Authorization", "Bearer " + subAdminToken)).andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + subAdminToken)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/roles").header("Authorization", "Bearer " + subAdminToken)).andExpect(status().isForbidden());

        assignment.setActive(false);
        mockMvc.perform(get("/api/admin/dashboard/stats").header("Authorization", "Bearer " + subAdminToken)).andExpect(status().isForbidden());
    }

    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, TraceIdFilter.class, CustomAccessDeniedHandler.class, CustomAuthenticationEntryPoint.class, GlobalExceptionHandler.class})
    static class TestConfig {
        @Bean jakarta.persistence.EntityManagerFactory entityManagerFactory() { return mock(jakarta.persistence.EntityManagerFactory.class); }
        @Bean ObjectMapper objectMapper() { return new ObjectMapper().registerModule(new JavaTimeModule()); }
                @Bean org.springframework.beans.factory.FactoryBean<Object> googleLoginIdentity() {
            return new org.springframework.beans.factory.FactoryBean<>() {
                @Override public Object getObject() throws Exception {
                    return mock(Class.forName("com.olp.service.GoogleLoginIdentity"));
                }
                @Override public Class<?> getObjectType() {
                    try { return Class.forName("com.olp.service.GoogleLoginIdentity"); }
                    catch (ClassNotFoundException e) { throw new RuntimeException(e); }
                }
            };
        }    
        @Bean JwtUtil jwtUtil() { return new JwtUtil(TEST_SECRET, 3_600_000L); }
        @Bean TokenBlacklistService tokenBlacklistService() { return new TokenBlacklistService(); }
        @Bean UserRepository userRepository() { return mock(UserRepository.class); }
        @Bean AdminRoleAssignmentRepository adminRoleAssignmentRepository() { return mock(AdminRoleAssignmentRepository.class); }
        @Bean InstructorProfileRepository instructorProfileRepository() { return mock(InstructorProfileRepository.class); }
        @Bean EmailService emailService() { return mock(EmailService.class); }

        @Bean JwtAuthenticationFilter jwtAuthenticationFilter(
                JwtUtil jwtUtil, UserRepository userRepository, ObjectMapper objectMapper,
                TokenBlacklistService tokenBlacklistService, AdminRoleAssignmentRepository roleRepo) {
            JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtUtil, userRepository, objectMapper, tokenBlacklistService);
            ReflectionTestUtils.setField(filter, "adminRoleAssignmentRepository", roleRepo);
            return filter;
        }

        @Bean AuthService authService(UserRepository u, InstructorProfileRepository i, JwtUtil j, TokenBlacklistService t, EmailService e) {
            return new AuthService(u, i, new BCryptPasswordEncoder(), j, t, e);
        }
        @Bean AuthController authController(AuthService s) { return new AuthController(s); }
        @Bean AdminService adminService() { return mock(AdminService.class); }
        @Bean AdminController adminController(AdminService s) { return new AdminController(s); }
        @Bean AdminAuditService adminAuditService() { return mock(AdminAuditService.class); }
        @Bean AdminAuditController adminAuditController(AdminAuditService s) { return new AdminAuditController(s); }
        @Bean PaymentAuditService paymentAuditService() { return mock(PaymentAuditService.class); }
        @Bean PaymentService paymentService() { return mock(PaymentService.class); }
        @Bean PaymentController paymentController(PaymentService s) { return new PaymentController(s); }
        @Bean CouponService couponService() { return mock(CouponService.class); }
        @Bean CouponController couponController(CouponService s) { return new CouponController(s); }
        @Bean InstructorPayoutService payoutService() { return mock(InstructorPayoutService.class); }
        @Bean InstructorPayoutController instructorPayoutController(InstructorPayoutService s) { return new InstructorPayoutController(s); }
    }
}