package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.exception.DuplicateEmailException;
import com.olp.repository.*;
import com.olp.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 100% self-contained JUnit 5 service-layer test suite for all 14 Admin features:
 * ADM-015, ADM-017..ADM-026, ADM-029, and ADM-027.
 */
@ExtendWith(MockitoExtension.class)
class AdminFeaturesServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private CourseSubmissionRepository courseSubmissionRepository;
    @Mock private EmailService emailService;
    @Mock private AdminAuditService adminAuditService;
    @Mock private AdminAuditLogRepository adminAuditLogRepository;
    @Mock private JwtUtil jwtUtil;
    @Mock private CourseInstructorRepository courseInstructorRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private CertificateRepository certificateRepository;
    @Mock private ReviewRepository reviewRepository;
    @Mock private AdminRoleAssignmentRepository adminRoleAssignmentRepository;

    private AdminService adminService;

    private User adminUser;
    private User studentUser;
    private User pendingInstructor;
    private User activeInstructor;
    private Course course;

    @BeforeEach
    void setUp() {
        adminService = new AdminService(
                userRepository,
                courseRepository,
                courseSubmissionRepository,
                emailService,
                adminAuditService);
        ReflectionTestUtils.setField(adminService, "jwtUtil", jwtUtil);
        ReflectionTestUtils.setField(adminService, "courseInstructorRepository", courseInstructorRepository);
        ReflectionTestUtils.setField(adminService, "enrollmentRepository", enrollmentRepository);
        ReflectionTestUtils.setField(adminService, "paymentRepository", paymentRepository);
        ReflectionTestUtils.setField(adminService, "certificateRepository", certificateRepository);
        ReflectionTestUtils.setField(adminService, "reviewRepository", reviewRepository);
        ReflectionTestUtils.setField(adminService, "adminRoleAssignmentRepository", adminRoleAssignmentRepository);

        adminUser = new User("Admin Root", "admin@olp.com", "hash", "admin", "active");
        adminUser.setId(1);

        studentUser = new User("Alice Student", "alice@olp.com", "hash", "student", "active");
        studentUser.setId(2);

        pendingInstructor = new User("Pending Inst", "pending@olp.com", "hash", "instructor", "pending");
        pendingInstructor.setId(3);

        activeInstructor = new User("Active Inst", "inst@olp.com", "hash", "instructor", "active");
        activeInstructor.setId(4);

        course = new Course(activeInstructor, "Spring Boot 101", "Backend course", "pending_review");
        course.setId(10);
    }

    // ADM-015: Audit log recording + filtering
    @Test
    void adm015_auditLogHookAndFilterQuery_workEndToEnd() {
        when(userRepository.findById(2)).thenReturn(Optional.of(studentUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        adminService.suspendUser(2);
        verify(adminAuditService).recordLog(
                eq("USER_SUSPENDED"), eq("USER"), eq("2"), eq("Alice Student"),
                anyString(), eq("active"), eq("suspended"));

        AdminAuditService realAuditService = new AdminAuditService(adminAuditLogRepository, userRepository);
        AdminAuditLog entry = new AdminAuditLog(adminUser, "COURSE_APPROVED", "COURSE", "10",
                "Spring Boot 101", "Approved", "PENDING_REVIEW", "PUBLISHED", "127.0.0.1");
        LocalDateTime start = LocalDateTime.now().minusDays(1);
        LocalDateTime end = LocalDateTime.now().plusDays(1);
        when(adminAuditLogRepository.findWithFilters(
                eq(1), eq("COURSE_APPROVED"), eq("COURSE"), eq(start), eq(end), eq("Spring"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(Collections.singletonList(entry)));

        PageResponse<AdminAuditLogResponse> page = realAuditService.getAuditLogs(
                1, " COURSE_APPROVED ", " COURSE ", start, end, " Spring ", 0, 10, "createdAt", "desc");
        assertEquals(1, page.getContent().size());
        assertEquals("COURSE_APPROVED", page.getContent().get(0).getAction());
    }

    // ADM-017: activateUser only from suspended
    @Test
    void adm017_activateUser_allowsSuspended_blocksPendingRejectedAndActive() {
        studentUser.setAccountStatus("suspended");
        when(userRepository.findById(2)).thenReturn(Optional.of(studentUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        assertEquals("active", adminService.activateUser(2).getAccountStatus());

        when(userRepository.findById(3)).thenReturn(Optional.of(pendingInstructor));
        assertThrows(IllegalArgumentException.class, () -> adminService.activateUser(3));

        pendingInstructor.setAccountStatus("rejected");
        assertThrows(IllegalArgumentException.class, () -> adminService.activateUser(3));

        studentUser.setAccountStatus("active");
        assertThrows(IllegalArgumentException.class, () -> adminService.activateUser(2));
    }

    // ADM-018: Course status transitions (happy paths + all invalid paths)
    @Test
    void adm018_courseStatusTransitions_enforcesValidAndInvalidTransitions() {
        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(courseRepository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));

        assertEquals("published", adminService.approveCourse(10).getStatus());
        assertThrows(IllegalArgumentException.class, () -> adminService.approveCourse(10));
        assertThrows(IllegalArgumentException.class, () -> adminService.rejectCourse(10, new RejectCourseRequest("No")));
        assertThrows(IllegalArgumentException.class, () -> adminService.requestChanges(10, new CourseReviewRequest("Fix")));
        assertEquals("draft", adminService.unpublishCourse(10).getStatus());

        assertThrows(IllegalArgumentException.class, () -> adminService.approveCourse(10));
        assertThrows(IllegalArgumentException.class, () -> adminService.rejectCourse(10, new RejectCourseRequest("No")));
        assertThrows(IllegalArgumentException.class, () -> adminService.requestChanges(10, new CourseReviewRequest("Fix")));
        assertThrows(IllegalArgumentException.class, () -> adminService.unpublishCourse(10));

        course.setStatus(CourseStatus.PENDING_REVIEW);
        assertThrows(IllegalArgumentException.class, () -> adminService.unpublishCourse(10));
        assertEquals("changes_requested", adminService.requestChanges(10, new CourseReviewRequest("Add quiz")).getStatus());
    }

    // ADM-019: Require non-blank rejection reason
    @Test
    void adm019_rejectCourse_blocksBlankOrNullReason_acceptsValidReason() {
        when(courseRepository.findById(10)).thenReturn(Optional.of(course));

        assertThrows(IllegalArgumentException.class, () -> adminService.rejectCourse(10, new RejectCourseRequest("   ")));
        assertThrows(IllegalArgumentException.class, () -> adminService.rejectCourse(10, null));

        when(courseRepository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));
        AdminCourseResponse res = adminService.rejectCourse(10, new RejectCourseRequest("Missing syllabus"));
        assertEquals("rejected", res.getStatus());
        assertEquals("Missing syllabus", res.getRejectionReason());
    }

    // ADM-020: Instructor approval/rejection emails + fault tolerance
    @Test
    void adm020_instructorDecisionEmails_sentAndFailureDoesNotRollBack() {
        when(userRepository.findById(3)).thenReturn(Optional.of(pendingInstructor));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new RuntimeException("SMTP down"))
                .when(emailService).sendInstructorApprovalEmail(anyString(), anyString(), anyBoolean());

        assertEquals("active", adminService.approveInstructor(3).getAccountStatus());
        verify(emailService).sendInstructorApprovalEmail("pending@olp.com", "Pending Inst", true);

        pendingInstructor.setAccountStatus("pending");
        assertEquals("rejected", adminService.rejectInstructor(3).getAccountStatus());
        verify(emailService).sendInstructorApprovalEmail("pending@olp.com", "Pending Inst", false);
    }

    // ADM-021: Admin create student/instructor account
    @Test
    void adm021_createUser_coversProvidedAndGeneratedPassword_andRejectsInvalidInputs() {
        when(userRepository.existsByEmail(anyString())).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(50);
            return u;
        });

        AdminUserResponse autoPass = adminService.createUser(new AdminCreateUserRequest("Auto", "auto@olp.com", "student", null));
        assertEquals("student", autoPass.getRole());
        verify(emailService).sendAccountCreatedEmail(eq("auto@olp.com"), eq("Auto"), eq("student"), argThat(p -> p.length() == 12));

        AdminUserResponse inst = adminService.createUser(new AdminCreateUserRequest("Bob", "bob@olp.com", "instructor", "StrongPass1!"));
        assertEquals("instructor", inst.getRole());
        verify(emailService).sendAccountCreatedEmail("bob@olp.com", "Bob", "instructor", "StrongPass1!");
        verify(adminAuditService, times(2)).recordLog(eq("USER_CREATED"), eq("USER"), eq("50"), anyString(), anyString(), isNull(), eq("active"));

        assertThrows(IllegalArgumentException.class,
                () -> adminService.createUser(new AdminCreateUserRequest("Short", "s@olp.com", "student", "123")));
        assertThrows(IllegalArgumentException.class,
                () -> adminService.createUser(new AdminCreateUserRequest("Admin", "a@olp.com", "admin", "StrongPass1!")));

        when(userRepository.existsByEmail("dup@olp.com")).thenReturn(true);
        assertThrows(DuplicateEmailException.class,
                () -> adminService.createUser(new AdminCreateUserRequest("Dup", "dup@olp.com", "student", null)));
    }

    // ADM-022: Admin update user details without admin promotion
    @Test
    void adm022_updateUser_coversUpdatesSameEmailEmptyRequestAndGuards() {
        when(userRepository.findById(2)).thenReturn(Optional.of(studentUser));
        when(userRepository.existsByEmail("alice.new@olp.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminUserResponse updated = adminService.updateUser(2,
                new AdminUpdateUserRequest("Alice Updated", "alice.new@olp.com", "instructor"));
        assertEquals("Alice Updated", updated.getName());
        assertEquals("instructor", updated.getRole());

        AdminUserResponse sameEmail = adminService.updateUser(2,
                new AdminUpdateUserRequest("Alice Again", "alice.new@olp.com", null));
        assertEquals("Alice Again", sameEmail.getName());

        assertThrows(IllegalArgumentException.class,
                () -> adminService.updateUser(2, new AdminUpdateUserRequest(null, null, null)));
        assertThrows(IllegalArgumentException.class,
                () -> adminService.updateUser(2, new AdminUpdateUserRequest(null, null, "admin")));

        when(userRepository.existsByEmail("taken@olp.com")).thenReturn(true);
        assertThrows(DuplicateEmailException.class,
                () -> adminService.updateUser(2, new AdminUpdateUserRequest(null, "taken@olp.com", null)));
    }

    // ADM-023: Admin-triggered password reset
    @Test
    void adm023_triggerPasswordReset_sendsResetEmailAndBlocksRejected() {
        when(userRepository.findById(2)).thenReturn(Optional.of(studentUser));
        when(jwtUtil.generatePasswordResetToken(2, 15 * 60 * 1000L)).thenReturn("secret-reset-jwt");

        ApiResponse response = adminService.triggerPasswordReset(2);
        assertTrue(response.isSuccess());
        assertFalse(response.getMessage().contains("secret-reset-jwt"));
        verify(emailService).sendPasswordResetLinkEmail(eq("alice@olp.com"), eq("Alice Student"), contains("token=secret-reset-jwt"), eq(15));
        verify(adminAuditService).recordLog(eq("USER_PASSWORD_RESET_TRIGGERED"), eq("USER"), eq("2"), anyString(), anyString(), isNull(), isNull());

        pendingInstructor.setAccountStatus("rejected");
        when(userRepository.findById(3)).thenReturn(Optional.of(pendingInstructor));
        assertThrows(IllegalArgumentException.class, () -> adminService.triggerPasswordReset(3));
    }

    // ADM-024: Archive course (PUBLISHED & DRAFT allowed; ARCHIVED & PENDING_REVIEW blocked)
    @Test
    void adm024_archiveCourse_allowsPublishedAndDraft_blocksArchivedAndPending() {
        course.setStatus(CourseStatus.PUBLISHED);
        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(courseRepository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));
        assertEquals("archived", adminService.archiveCourse(10).getStatus());

        assertThrows(IllegalArgumentException.class, () -> adminService.archiveCourse(10));

        course.setStatus(CourseStatus.DRAFT);
        assertEquals("archived", adminService.archiveCourse(10).getStatus());

        course.setStatus(CourseStatus.PENDING_REVIEW);
        assertThrows(IllegalArgumentException.class, () -> adminService.archiveCourse(10));
    }

    // ADM-025: Assign / reassign / remove course instructors
    @Test
    void adm025_assignReassignAndRemoveCourseInstructor_coversAllPaths() {
        User coInst = new User("Co Inst", "co@olp.com", "hash", "instructor", "active");
        coInst.setId(5);
        User newOwner = new User("New Owner", "newowner@olp.com", "hash", "instructor", "active");
        newOwner.setId(6);

        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(userRepository.findById(5)).thenReturn(Optional.of(coInst));
        when(userRepository.findById(6)).thenReturn(Optional.of(newOwner));
        when(userRepository.findById(3)).thenReturn(Optional.of(pendingInstructor));
        when(courseRepository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));

        when(courseInstructorRepository.existsByCourseIdAndInstructorId(10, 5)).thenReturn(false);
        CourseInstructorResponse coRes = adminService.assignCourseInstructor(10, new AssignCourseInstructorRequest(5, "CO_INSTRUCTOR"));
        assertEquals(CourseInstructorRole.CO_INSTRUCTOR, coRes.getRole());

        when(courseInstructorRepository.findByCourseIdAndInstructorId(eq(10), anyInt())).thenReturn(Optional.empty());
        CourseInstructorResponse ownerRes = adminService.assignCourseInstructor(10, new AssignCourseInstructorRequest(6, "OWNER"));
        assertEquals(CourseInstructorRole.OWNER, ownerRes.getRole());
        verify(emailService).sendCourseInstructorChangeEmail(eq("inst@olp.com"), anyString(), eq("Spring Boot 101"), eq("REASSIGNED"), anyString());

        CourseInstructor mapping = new CourseInstructor(course, coInst, CourseInstructorRole.CO_INSTRUCTOR);
        when(courseInstructorRepository.findByCourseIdAndInstructorId(10, 5)).thenReturn(Optional.of(mapping));
        adminService.removeCourseInstructor(10, 5);
        verify(courseInstructorRepository).delete(mapping);
        verify(emailService).sendCourseInstructorChangeEmail(eq("co@olp.com"), anyString(), eq("Spring Boot 101"), eq("REMOVED"), anyString());

        assertThrows(IllegalArgumentException.class,
                () -> adminService.assignCourseInstructor(10, new AssignCourseInstructorRequest(3, "CO_INSTRUCTOR")));
        when(userRepository.findById(6)).thenReturn(Optional.of(newOwner));
        assertThrows(IllegalArgumentException.class, () -> adminService.removeCourseInstructor(10, 6));
    }

    // ADM-026: Platform statistics dashboard
    @Test
    void adm026_getDashboardStats_returnsCountsAndConditionalRevenue() {
        when(userRepository.countUsersByRole()).thenReturn(List.of(
                new Object[]{"student", 80L},
                new Object[]{"instructor", 10L}
        ));
        when(courseRepository.countCoursesByStatus()).thenReturn(List.of(
                new Object[]{CourseStatus.PUBLISHED, 6L},
                new Object[]{CourseStatus.ARCHIVED, 2L}
        ));
        when(enrollmentRepository.count()).thenReturn(200L);
        when(paymentRepository.summarizeSuccessfulPayments())
                .thenReturn(Collections.singletonList(new Object[]{3L, new BigDecimal("1500.00")}));

        AdminDashboardStatsResponse withRev = adminService.getDashboardStats();
        assertEquals(90L, withRev.getTotalUsers());
        assertEquals(6L, withRev.getActiveCourses());
        assertEquals(200L, withRev.getTotalEnrollments());
        assertTrue(withRev.isRevenueAvailable());
        assertEquals(new BigDecimal("1500.00"), withRev.getTotalRevenue());

        when(paymentRepository.summarizeSuccessfulPayments())
                .thenReturn(Collections.singletonList(new Object[]{0L, BigDecimal.ZERO}));
        AdminDashboardStatsResponse noRev = adminService.getDashboardStats();
        assertFalse(noRev.isRevenueAvailable());
        assertNull(noRev.getTotalRevenue());
    }

    // ADM-029: Instructor performance metrics (sorted + empty/null data)
    @Test
    void adm029_getInstructorPerformance_returnsSortedMetricsAndHandlesEmptyData() {
        when(courseRepository.summarizeCoursesByInstructor()).thenReturn(List.of(
                new Object[]{4, "Active Inst", "inst@olp.com", 2L, 1L},
                new Object[]{5, "Top Inst", "top@olp.com", 4L, 4L}
        ));
        when(enrollmentRepository.countEnrollmentsByInstructor()).thenReturn(List.of(
                new Object[]{4, 20L},
                new Object[]{5, 100L}
        ));
        when(certificateRepository.countCertificatesByInstructor()).thenReturn(List.of(
                new Object[]{4, 10L},
                new Object[]{5, 80L}
        ));
        when(reviewRepository.summarizeRatingsByInstructor()).thenReturn(List.of(
                new Object[]{4, 4.2, 5L},
                new Object[]{5, 4.9, 40L}
        ));

        List<InstructorPerformanceResponse> metrics = adminService.getInstructorPerformance("totalEnrollments", "desc");
        assertEquals(2, metrics.size());
        assertEquals(5, metrics.get(0).getInstructorId());
        assertEquals(80.0, metrics.get(0).getCompletionRate());
        assertEquals(4.9, metrics.get(0).getAverageRating());

        when(courseRepository.summarizeCoursesByInstructor())
                .thenReturn(Collections.singletonList(new Object[]{4, "Active Inst", "inst@olp.com", 1L, 0L}));
        when(enrollmentRepository.countEnrollmentsByInstructor()).thenReturn(List.of());
        when(certificateRepository.countCertificatesByInstructor()).thenReturn(List.of());
        when(reviewRepository.summarizeRatingsByInstructor()).thenReturn(List.of());

        List<InstructorPerformanceResponse> empty = adminService.getInstructorPerformance("totalCourses", "asc");
        assertNull(empty.get(0).getCompletionRate());
        assertNull(empty.get(0).getAverageRating());
    }

    // ADM-027: Assign and revoke admin / sub-admin / super-admin roles
    @Test
    void adm027_assignAndRevokeAdminRole_coversSubAdminSuperAdminInvalidPermAndRevoke() {
        when(userRepository.findById(2)).thenReturn(Optional.of(studentUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(adminRoleAssignmentRepository.findByUserId(2)).thenReturn(Optional.empty());
        when(adminRoleAssignmentRepository.save(any(AdminRoleAssignment.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminRoleAssignmentResponse sub = adminService.assignAdminRole(
                new AdminRoleAssignRequest(2, "SUB_ADMIN", Set.of("ANALYTICS_VIEW", "AUDIT_VIEW")), adminUser);
        assertEquals("SUB_ADMIN", sub.getAdminRole());
        assertEquals(2, sub.getPermissions().size());

        assertThrows(IllegalArgumentException.class, () -> adminService.assignAdminRole(
                new AdminRoleAssignRequest(2, "SUB_ADMIN", Set.of("BAD_PERM")), adminUser));

        AdminRoleAssignmentResponse sup = adminService.assignAdminRole(
                new AdminRoleAssignRequest(2, "SUPER_ADMIN", null), adminUser);
        assertEquals("SUPER_ADMIN", sup.getAdminRole());
        assertEquals(AdminPermission.values().length, sup.getPermissions().size());

        AdminRoleAssignment saved = new AdminRoleAssignment(studentUser, "SUPER_ADMIN", "ANALYTICS_VIEW", adminUser);
        when(adminRoleAssignmentRepository.findByUserId(2)).thenReturn(Optional.of(saved));
        AdminRoleAssignmentResponse revoked = adminService.revokeAdminRole(2);
        assertFalse(revoked.isActive());
        assertTrue(revoked.getPermissions().isEmpty());
        assertEquals("student", studentUser.getRole());
    }
}