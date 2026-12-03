package com.olp.service;

import com.olp.dto.AdminDashboardStatsResponse;
import com.olp.dto.InstructorPerformanceResponse;
import com.olp.repository.CertificateRepository;
import com.olp.repository.ReviewRepository;
import com.olp.repository.EnrollmentRepository;
import com.olp.repository.PaymentRepository;
import java.math.BigDecimal;
import com.olp.dto.AssignCourseInstructorRequest;
import com.olp.dto.CourseInstructorResponse;
import com.olp.entity.CourseInstructor;
import com.olp.entity.CourseInstructorRole;
import com.olp.repository.CourseInstructorRepository;
import org.springframework.test.util.ReflectionTestUtils;
import com.olp.dto.ApiResponse; 
import com.olp.security.JwtUtil;
import com.olp.exception.DuplicateEmailException;
import com.olp.dto.AdminUpdateUserRequest;
import com.olp.dto.AdminCourseResponse;
import com.olp.dto.AdminUserResponse;
import com.olp.dto.CourseReviewRequest;
import com.olp.dto.PageResponse;
import com.olp.dto.RejectCourseRequest;
import com.olp.entity.Course;
import com.olp.entity.CourseStatus;
import com.olp.entity.CourseSubmission;
import com.olp.entity.User;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseRepository;
import com.olp.repository.CourseSubmissionRepository;
import com.olp.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private CourseSubmissionRepository courseSubmissionRepository;

    @Mock
    private EmailService emailService;
    @Mock
    private JwtUtil jwtUtil;
    @Mock private CourseInstructorRepository courseInstructorRepository;
    @Mock private EnrollmentRepository enrollmentRepository; 
    @Mock private PaymentRepository paymentRepository;
    @Mock
private CertificateRepository certificateRepository;

@Mock
private ReviewRepository reviewRepository;
    @InjectMocks
    private AdminService adminService;

    private User sampleStudent;
    private User pendingInstructor;
    private User adminUser;
    private Course sampleCourse;

    @BeforeEach
    void setUp() {
        sampleStudent = new User("Alice", "alice@student.com", "hash", "student", "active");
        sampleStudent.setId(1);

        pendingInstructor = new User("Dr. Chen", "chen@instructor.com", "hash", "instructor", "pending");
        pendingInstructor.setId(2);

        adminUser = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        adminUser.setId(3);

        sampleCourse = new Course(pendingInstructor, "Java 101", "Basics of Java", "pending_review");
        sampleCourse.setId(10);
        ReflectionTestUtils.setField(adminService, "jwtUtil", jwtUtil);
        ReflectionTestUtils.setField(adminService, "courseInstructorRepository", courseInstructorRepository);    
        ReflectionTestUtils.setField(adminService, "enrollmentRepository", enrollmentRepository);
        ReflectionTestUtils.setField(adminService, "paymentRepository", paymentRepository);
        ReflectionTestUtils.setField(adminService, "certificateRepository", certificateRepository);
ReflectionTestUtils.setField(adminService, "reviewRepository", reviewRepository);
    }

    @Test
  void testUpdateUser_Success() {
      AdminUpdateUserRequest req = new AdminUpdateUserRequest("Alice Updated", "alice.new@student.com", "instructor");
      when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));
      when(userRepository.existsByEmail("alice.new@student.com")).thenReturn(false);
      when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

      AdminUserResponse res = adminService.updateUser(1, req);

      assertEquals("Alice Updated", res.getName());
      assertEquals("alice.new@student.com", res.getEmail());
      assertEquals("instructor", res.getRole());
      verify(userRepository).save(sampleStudent);
  }

  @Test
  void testUpdateUser_SameEmailAllowed_Success() {
      AdminUpdateUserRequest req = new AdminUpdateUserRequest("Alice Renamed", "alice@student.com", null);
      when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));
      when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

      AdminUserResponse res = adminService.updateUser(1, req);

      assertEquals("Alice Renamed", res.getName());
      verify(userRepository, never()).existsByEmail(anyString());
  }

  @Test
  void testUpdateUser_DuplicateEmail_ThrowsDuplicateEmailException() {
      AdminUpdateUserRequest req = new AdminUpdateUserRequest(null, "taken@olp.com", null);
      when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));
      when(userRepository.existsByEmail("taken@olp.com")).thenReturn(true);

      assertThrows(DuplicateEmailException.class, () -> adminService.updateUser(1, req));
      verify(userRepository, never()).save(any());
  }

  @Test
  void testUpdateUser_AdminPromotionRejected_ThrowsIllegalArgumentException() {
      AdminUpdateUserRequest req = new AdminUpdateUserRequest(null, null, "admin");
      when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));

      assertThrows(IllegalArgumentException.class, () -> adminService.updateUser(1, req));
      verify(userRepository, never()).save(any());
  }

  @Test
  void testUpdateUser_NoFieldsProvided_ThrowsIllegalArgumentException() {
      AdminUpdateUserRequest req = new AdminUpdateUserRequest(null, null, null);

      assertThrows(IllegalArgumentException.class, () -> adminService.updateUser(1, req));
      verify(userRepository, never()).save(any());
  }
    @Test
  void testTriggerPasswordReset_Success() {
      when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));
      when(jwtUtil.generatePasswordResetToken(1, 15 * 60 * 1000L)).thenReturn("reset-jwt-token");

      ApiResponse response = adminService.triggerPasswordReset(1);

      assertTrue(response.isSuccess());
      assertTrue(response.getMessage().contains("alice@student.com"));
      assertFalse(response.getMessage().contains("reset-jwt-token"));
      verify(emailService).sendPasswordResetLinkEmail(
              eq("alice@student.com"),
              eq("Alice"),
              contains("token=reset-jwt-token"),
              eq(15));
  }

  @Test
  void testTriggerPasswordReset_RejectedAccount_ThrowsException() {
      pendingInstructor.setAccountStatus("rejected");
      when(userRepository.findById(2)).thenReturn(Optional.of(pendingInstructor));

      assertThrows(IllegalArgumentException.class, () -> adminService.triggerPasswordReset(2));
      verify(emailService, never()).sendPasswordResetLinkEmail(any(), any(), any(), anyInt());
  }

  @Test
  void testTriggerPasswordReset_WithCustomPublicApiUrl_GeneratesConfiguredResetLink() {
      when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));
      when(jwtUtil.generatePasswordResetToken(1, 15 * 60 * 1000L)).thenReturn("custom-jwt-token");

      adminService.setPublicApiUrl("https://admin.production.com/");
      ApiResponse response = adminService.triggerPasswordReset(1);

      assertTrue(response.isSuccess());
      verify(emailService).sendPasswordResetLinkEmail(
              eq("alice@student.com"),
              eq("Alice"),
              eq("https://admin.production.com/api/auth/password-reset/confirm?token=custom-jwt-token"),
              eq(15));
  }
    @Test
    void testGetUsers_WithFilters() {
        Page<User> userPage = new PageImpl<>(List.of(sampleStudent, adminUser));
        when(userRepository.findUsersWithFilters(any(), any(), any(), any(Pageable.class))).thenReturn(userPage);

        PageResponse<AdminUserResponse> result = adminService.getUsers("student", "active", "alice", 0, 10, "createdAt", "desc");

        assertNotNull(result);
        assertEquals(2, result.getContent().size());
        verify(userRepository, times(1)).findUsersWithFilters(eq("student"), eq("active"), eq("alice"), any(Pageable.class));
    }

    @Test
    void testGetPendingInstructors() {
        Page<User> pendingPage = new PageImpl<>(List.of(pendingInstructor));
        when(userRepository.findByRoleAndAccountStatus(eq("instructor"), eq("pending"), any(Pageable.class))).thenReturn(pendingPage);

        PageResponse<AdminUserResponse> result = adminService.getPendingInstructors(0, 10);

        assertNotNull(result);
        assertEquals(1, result.getContent().size());
        assertEquals("pending", result.getContent().get(0).getAccountStatus());
        verify(userRepository, times(1)).findByRoleAndAccountStatus(eq("instructor"), eq("pending"), any(Pageable.class));
    }

    @Test
    void testApproveInstructor_Success() {
        when(userRepository.findById(2)).thenReturn(Optional.of(pendingInstructor));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminUserResponse response = adminService.approveInstructor(2);

        assertNotNull(response);
        assertEquals("active", response.getAccountStatus());
        verify(userRepository, times(1)).save(pendingInstructor);
        verify(emailService).sendInstructorApprovalEmail("chen@instructor.com", "Dr. Chen", true);
    }

    @Test
    void testApproveInstructor_NotAnInstructor_ThrowsException() {
        when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                adminService.approveInstructor(1)
        );

        assertTrue(exception.getMessage().contains("Only users with role 'instructor'"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void testRejectInstructor_Success() {
        when(userRepository.findById(2)).thenReturn(Optional.of(pendingInstructor));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminUserResponse response = adminService.rejectInstructor(2);

        assertNotNull(response);
        assertEquals("rejected", response.getAccountStatus());
        verify(userRepository, times(1)).save(pendingInstructor);
        verify(emailService).sendInstructorApprovalEmail("chen@instructor.com", "Dr. Chen", false);
    }

    @Test
    void testSuspendUser_Success() {
        when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminUserResponse response = adminService.suspendUser(1);

        assertNotNull(response);
        assertEquals("suspended", response.getAccountStatus());
        verify(userRepository, times(1)).save(sampleStudent);
    }

    @Test
    void testSuspendAdmin_ThrowsException() {
        when(userRepository.findById(3)).thenReturn(Optional.of(adminUser));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                adminService.suspendUser(3)
        );

        assertTrue(exception.getMessage().contains("Admin accounts cannot be suspended"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void testActivateUser_Success() {
        sampleStudent.setAccountStatus("suspended");
        when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminUserResponse response = adminService.activateUser(1);

        assertNotNull(response);
        assertEquals("active", response.getAccountStatus());
        verify(userRepository, times(1)).save(sampleStudent);
    }
    @Test
    void testActivateUser_PendingInstructor_ThrowsException() {
        when(userRepository.findById(2)).thenReturn(Optional.of(pendingInstructor));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                adminService.activateUser(2)
        );

        assertTrue(exception.getMessage().contains("pending"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void testActivateUser_RejectedInstructor_ThrowsException() {
        pendingInstructor.setAccountStatus("rejected");
        when(userRepository.findById(2)).thenReturn(Optional.of(pendingInstructor));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                adminService.activateUser(2)
        );

        assertTrue(exception.getMessage().contains("rejected"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void testActivateUser_AlreadyActive_ThrowsException() {
        sampleStudent.setAccountStatus("active");
        when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                adminService.activateUser(1)
        );

        assertTrue(exception.getMessage().contains("Only suspended accounts can be reactivated"));
        verify(userRepository, never()).save(any());
    }

    @Test
  void testAssignCourseInstructor_CoInstructor_Success() {
      User activeInst = new User("Active Inst", "active.inst@olp.com", "hash", "instructor", "active");
      activeInst.setId(20);
      when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));
      when(userRepository.findById(20)).thenReturn(Optional.of(activeInst));
      when(courseInstructorRepository.existsByCourseIdAndInstructorId(10, 20)).thenReturn(false);

      CourseInstructorResponse res = adminService.assignCourseInstructor(10, new AssignCourseInstructorRequest(20, "CO_INSTRUCTOR"));

      assertNotNull(res);
      assertEquals(20, res.getInstructorId());
      assertEquals(CourseInstructorRole.CO_INSTRUCTOR, res.getRole());
      verify(courseInstructorRepository).save(any(CourseInstructor.class));
      verify(emailService).sendCourseInstructorChangeEmail(
              eq("active.inst@olp.com"), eq("Active Inst"), eq("Java 101"), eq("ASSIGNED"), anyString());
  }

  @Test
  void testAssignCourseInstructor_ReassignOwner_NotifiesPreviousOwner() {
      User activeInst = new User("New Owner", "new.owner@olp.com", "hash", "instructor", "active");
      activeInst.setId(21);
      when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));
      when(userRepository.findById(21)).thenReturn(Optional.of(activeInst));
      when(courseRepository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));
      when(courseInstructorRepository.findByCourseIdAndInstructorId(eq(10), anyInt())).thenReturn(Optional.empty());

      CourseInstructorResponse res = adminService.assignCourseInstructor(10, new AssignCourseInstructorRequest(21, "OWNER"));

      assertEquals(CourseInstructorRole.OWNER, res.getRole());
      assertEquals(activeInst, sampleCourse.getInstructor());
      verify(emailService).sendCourseInstructorChangeEmail(
              eq("chen@instructor.com"), eq("Dr. Chen"), eq("Java 101"), eq("REASSIGNED"), anyString());
      verify(emailService).sendCourseInstructorChangeEmail(
              eq("new.owner@olp.com"), eq("New Owner"), eq("Java 101"), eq("ASSIGNED"), anyString());
  }

  @Test
  void testAssignCourseInstructor_NonActiveInstructor_ThrowsException() {
      when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));
      when(userRepository.findById(2)).thenReturn(Optional.of(pendingInstructor));

      assertThrows(IllegalArgumentException.class,
              () -> adminService.assignCourseInstructor(10, new AssignCourseInstructorRequest(2, "CO_INSTRUCTOR")));
      verify(courseInstructorRepository, never()).save(any());
  }

  @Test
  void testAssignCourseInstructor_StudentRole_ThrowsException() {
      when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));
      when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));

      assertThrows(IllegalArgumentException.class,
              () -> adminService.assignCourseInstructor(10, new AssignCourseInstructorRequest(1, "CO_INSTRUCTOR")));
      verify(courseInstructorRepository, never()).save(any());
  }

  @Test
  void testRemoveCourseInstructor_Success() {
      User coInst = new User("Co Inst", "co@olp.com", "hash", "instructor", "active");
      coInst.setId(22);
      CourseInstructor mapping = new CourseInstructor(sampleCourse, coInst, CourseInstructorRole.CO_INSTRUCTOR);
      when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));
      when(userRepository.findById(22)).thenReturn(Optional.of(coInst));
      when(courseInstructorRepository.findByCourseIdAndInstructorId(10, 22)).thenReturn(Optional.of(mapping));

      adminService.removeCourseInstructor(10, 22);

      verify(courseInstructorRepository).delete(mapping);
      verify(emailService).sendCourseInstructorChangeEmail(
              eq("co@olp.com"), eq("Co Inst"), eq("Java 101"), eq("REMOVED"), anyString());
  }

  @Test
  void testRemoveCourseInstructor_PrimaryOwner_ThrowsException() {
      when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));
      when(userRepository.findById(2)).thenReturn(Optional.of(pendingInstructor));

      assertThrows(IllegalArgumentException.class, () -> adminService.removeCourseInstructor(10, 2));
      verify(courseInstructorRepository, never()).delete(any());
  }
    /** ADM-033: Soft-delete sets isDeleted/deleted status and anonymizes PII instead of hard deleting. */
    @Test
    void testDeleteUser_Success() {
        when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        adminService.deleteUser(1);

        assertTrue(sampleStudent.isDeleted());
        assertNotNull(sampleStudent.getDeletedAt());
        assertEquals("deleted", sampleStudent.getAccountStatus());
        assertEquals("Deleted User #1", sampleStudent.getName());
        assertTrue(sampleStudent.getEmail().startsWith("deleted_1_"));
        assertNull(sampleStudent.getPhoneNumber());
        verify(userRepository, times(1)).save(sampleStudent);
        verify(userRepository, never()).delete(any());
    }

    @Test
    void testDeleteUser_AlreadyDeleted_ThrowsException() {
        sampleStudent.setDeleted(true);
        sampleStudent.setAccountStatus("deleted");
        when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminService.deleteUser(1));
        assertTrue(ex.getMessage().contains("deleted user"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void testTriggerPasswordReset_SuspendedUser_ThrowsException() {
        sampleStudent.setAccountStatus("suspended");
        when(userRepository.findById(1)).thenReturn(Optional.of(sampleStudent));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminService.triggerPasswordReset(1));
        assertTrue(ex.getMessage().contains("suspended"));
    }

    @Test
    void testApproveInstructor_AlreadyActive_ThrowsException() {
        User activeInstructor = new User("Active Prof", "active@inst.com", "hash", "instructor", "active");
        activeInstructor.setId(22);
        when(userRepository.findById(22)).thenReturn(Optional.of(activeInstructor));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminService.approveInstructor(22));
        assertTrue(ex.getMessage().contains("Expected 'pending' or 'rejected'"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void testRejectInstructor_AlreadyActive_ThrowsException() {
        User activeInstructor = new User("Active Prof", "active@inst.com", "hash", "instructor", "active");
        activeInstructor.setId(22);
        when(userRepository.findById(22)).thenReturn(Optional.of(activeInstructor));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminService.rejectInstructor(22));
        assertTrue(ex.getMessage().contains("Expected 'pending'"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void testDeleteAdmin_ThrowsException() {
        when(userRepository.findById(3)).thenReturn(Optional.of(adminUser));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                adminService.deleteUser(3)
        );

        assertTrue(exception.getMessage().contains("Admin accounts cannot be deleted"));
        verify(userRepository, never()).delete(any());
    }

    @Test
    void testUserNotFound_ThrowsException() {
        when(userRepository.findById(999)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                adminService.approveInstructor(999)
        );
    }

    @Test
    void testGetCourses_WithFilters() {
        Page<Course> coursePage = new PageImpl<>(List.of(sampleCourse));
        when(courseRepository.findCoursesWithFilters(any(), any(), any(Pageable.class))).thenReturn(coursePage);

        PageResponse<AdminCourseResponse> result = adminService.getCourses("pending_review", "Java", 0, 10, "createdAt", "desc");

        assertNotNull(result);
        assertEquals(1, result.getContent().size());
        assertEquals("Java 101", result.getContent().get(0).getTitle());
        verify(courseRepository, times(1)).findCoursesWithFilters(eq(CourseStatus.PENDING_REVIEW), eq("java"), any(Pageable.class));
    }

    @Test
    void testGetPendingCourses() {
        Page<Course> coursePage = new PageImpl<>(List.of(sampleCourse));
        when(courseRepository.findByStatus(eq(CourseStatus.PENDING_REVIEW), any(Pageable.class))).thenReturn(coursePage);

        PageResponse<AdminCourseResponse> result = adminService.getPendingCourses(0, 10);

        assertNotNull(result);
        assertEquals(1, result.getContent().size());
        assertEquals("pending_review", result.getContent().get(0).getStatus());
        verify(courseRepository, times(1)).findByStatus(eq(CourseStatus.PENDING_REVIEW), any(Pageable.class));
    }

    @Test
    void testApproveCourse_Success() {
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));
        when(courseRepository.save(any(Course.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CourseSubmission sub = new CourseSubmission();
        sub.setId(1);
        when(courseSubmissionRepository.findLatestByCourseId(10)).thenReturn(Optional.of(sub));

        AdminCourseResponse response = adminService.approveCourse(10);

        assertNotNull(response);
        assertEquals("published", response.getStatus());
        assertNull(response.getRejectionReason());
        assertEquals("APPROVED", sub.getStatus());
        assertNotNull(sub.getReviewedAt());

        verify(courseRepository, times(1)).save(sampleCourse);
        verify(courseSubmissionRepository).save(sub);
        verify(emailService).sendCourseReviewDecisionEmail(
                eq("chen@instructor.com"), eq("Dr. Chen"), eq("Java 101"), eq("APPROVED"), isNull());
    }

    @Test
    void testRejectCourse_Success() {
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));
        when(courseRepository.save(any(Course.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CourseSubmission sub = new CourseSubmission();
        sub.setId(2);
        when(courseSubmissionRepository.findLatestByCourseId(10)).thenReturn(Optional.of(sub));

        RejectCourseRequest request = new RejectCourseRequest("Content is incomplete");
        AdminCourseResponse response = adminService.rejectCourse(10, request);

        assertNotNull(response);
        assertEquals("rejected", response.getStatus());
        assertEquals("Content is incomplete", response.getRejectionReason());
        assertEquals("REJECTED", sub.getStatus());
        assertEquals("Content is incomplete", sub.getReviewComments());
        assertNotNull(sub.getReviewedAt());

        verify(courseRepository, times(1)).save(sampleCourse);
        verify(courseSubmissionRepository).save(sub);
        verify(emailService).sendCourseReviewDecisionEmail(
                eq("chen@instructor.com"), eq("Dr. Chen"), eq("Java 101"), eq("REJECTED"), eq("Content is incomplete"));
    }
    @Test
    void testRejectCourse_BlankReason_ThrowsException() {
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminService.rejectCourse(10, new RejectCourseRequest("   ")));

        assertTrue(ex.getMessage().contains("Rejection reason cannot be blank"));
        verify(courseRepository, never()).save(any());
        verify(emailService, never()).sendCourseReviewDecisionEmail(any(), any(), any(), any(), any());
    }

    @Test
    void testRejectCourse_NullRequest_ThrowsException() {
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminService.rejectCourse(10, null));

        assertTrue(ex.getMessage().contains("Rejection reason cannot be blank"));
        verify(courseRepository, never()).save(any());
        verify(emailService, never()).sendCourseReviewDecisionEmail(any(), any(), any(), any(), any());
    }
    @Test
    void testRequestChanges_Success() {
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));
        when(courseRepository.save(any(Course.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CourseSubmission sub = new CourseSubmission();
        sub.setId(3);
        when(courseSubmissionRepository.findLatestByCourseId(10)).thenReturn(Optional.of(sub));

        CourseReviewRequest request = new CourseReviewRequest("Please provide exercises in module 2.");
        AdminCourseResponse response = adminService.requestChanges(10, request);

        assertNotNull(response);
        assertEquals("changes_requested", response.getStatus());
        assertEquals("Please provide exercises in module 2.", response.getRejectionReason());
        assertEquals(CourseStatus.CHANGES_REQUESTED, sampleCourse.getStatus());
        assertEquals("CHANGES_REQUESTED", sub.getStatus());
        assertEquals("Please provide exercises in module 2.", sub.getReviewComments());
        assertNotNull(sub.getReviewedAt());

        verify(courseRepository, times(1)).save(sampleCourse);
        verify(courseSubmissionRepository).save(sub);
        verify(emailService).sendCourseReviewDecisionEmail(
                eq("chen@instructor.com"), eq("Dr. Chen"), eq("Java 101"), eq("CHANGES_REQUESTED"), eq("Please provide exercises in module 2."));
    }

    @Test
    void testRequestChanges_BlankFeedback_ThrowsException() {
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));

        CourseReviewRequest request = new CourseReviewRequest("   ");
        assertThrows(IllegalArgumentException.class, () -> adminService.requestChanges(10, request));
        verify(courseRepository, never()).save(any());
        verify(emailService, never()).sendCourseReviewDecisionEmail(any(), any(), any(), any(), any());
    }

    @Test
    void testUnpublishCourse_Success() {
        sampleCourse.setStatus("published");
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));
        when(courseRepository.save(any(Course.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminCourseResponse response = adminService.unpublishCourse(10);

        assertNotNull(response);
        assertEquals("draft", response.getStatus());
        verify(courseRepository, times(1)).save(sampleCourse);
    }
    @Test
    void testApproveCourse_FromDraft_ThrowsException() {
        sampleCourse.setStatus(CourseStatus.DRAFT);
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminService.approveCourse(10));

        assertTrue(ex.getMessage().contains("DRAFT"));
        assertTrue(ex.getMessage().contains("PENDING_REVIEW"));
        verify(courseRepository, never()).save(any());
    }

    @Test
    void testApproveCourse_FromPublished_ThrowsException() {
        sampleCourse.setStatus(CourseStatus.PUBLISHED);
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminService.approveCourse(10));

        assertTrue(ex.getMessage().contains("PUBLISHED"));
        verify(courseRepository, never()).save(any());
    }

    @Test
    void testRejectCourse_FromDraft_ThrowsException() {
        sampleCourse.setStatus(CourseStatus.DRAFT);
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminService.rejectCourse(10, new RejectCourseRequest("Incomplete")));

        assertTrue(ex.getMessage().contains("DRAFT"));
        assertTrue(ex.getMessage().contains("PENDING_REVIEW"));
        verify(courseRepository, never()).save(any());
    }

    @Test
    void testRequestChanges_FromPublished_ThrowsException() {
        sampleCourse.setStatus(CourseStatus.PUBLISHED);
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminService.requestChanges(10, new CourseReviewRequest("Needs updates")));

        assertTrue(ex.getMessage().contains("PUBLISHED"));
        assertTrue(ex.getMessage().contains("PENDING_REVIEW"));
        verify(courseRepository, never()).save(any());
    }

    @Test
    void testUnpublishCourse_FromDraft_ThrowsException() {
        sampleCourse.setStatus(CourseStatus.DRAFT);
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminService.unpublishCourse(10));

        assertTrue(ex.getMessage().contains("DRAFT"));
        assertTrue(ex.getMessage().contains("PUBLISHED"));
        verify(courseRepository, never()).save(any());
    }

    @Test
    void testUnpublishCourse_FromPendingReview_ThrowsException() {
        sampleCourse.setStatus(CourseStatus.PENDING_REVIEW);
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> adminService.unpublishCourse(10));

        assertTrue(ex.getMessage().contains("PENDING_REVIEW"));
        verify(courseRepository, never()).save(any());
    }
    @Test
    void testArchiveCourse_FromPublished_Success() {
        sampleCourse.setStatus(CourseStatus.PUBLISHED);
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));
        when(courseRepository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminCourseResponse response = adminService.archiveCourse(10);

        assertNotNull(response);
        assertEquals("archived", response.getStatus());
        assertEquals(CourseStatus.ARCHIVED, sampleCourse.getStatus());
        verify(courseRepository, times(1)).save(sampleCourse);
    }

    @Test
    void testArchiveCourse_FromDraft_Success() {
        sampleCourse.setStatus(CourseStatus.DRAFT);
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));
        when(courseRepository.save(any(Course.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminCourseResponse response = adminService.archiveCourse(10);

        assertEquals("archived", response.getStatus());
        verify(courseRepository, times(1)).save(sampleCourse);
    }

    @Test
    void testArchiveCourse_AlreadyArchived_ThrowsException() {
        sampleCourse.setStatus(CourseStatus.ARCHIVED);
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));

        assertThrows(IllegalArgumentException.class, () -> adminService.archiveCourse(10));
        verify(courseRepository, never()).save(any());
    }

    @Test
    void testArchiveCourse_FromPendingReview_ThrowsException() {
        sampleCourse.setStatus(CourseStatus.PENDING_REVIEW);
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));

        assertThrows(IllegalArgumentException.class, () -> adminService.archiveCourse(10));
        verify(courseRepository, never()).save(any());
    }
    @Test
    void testDeleteCourse_Success() {
        when(courseRepository.findById(10)).thenReturn(Optional.of(sampleCourse));
        doNothing().when(courseRepository).delete(sampleCourse);

        adminService.deleteCourse(10);

        verify(courseRepository, times(1)).delete(sampleCourse);
    }

    @Test
    void testCourseNotFound_ThrowsException() {
        when(courseRepository.findById(999)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                adminService.approveCourse(999)
        );
    }

    @Test
  void testApproveInstructor_EmailFailure_DoesNotRollBackDecision() {
      when(userRepository.findById(2)).thenReturn(Optional.of(pendingInstructor));
      when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
      doThrow(new RuntimeException("SMTP unavailable"))
              .when(emailService).sendInstructorApprovalEmail(anyString(), anyString(), eq(true));

      AdminUserResponse response = adminService.approveInstructor(2);

      assertNotNull(response);
      assertEquals("active", response.getAccountStatus());
      verify(userRepository, times(1)).save(pendingInstructor);
  }

  @Test
  void testRejectInstructor_EmailFailure_DoesNotRollBackDecision() {
      when(userRepository.findById(2)).thenReturn(Optional.of(pendingInstructor));
      when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
      doThrow(new RuntimeException("SMTP unavailable"))
              .when(emailService).sendInstructorApprovalEmail(anyString(), anyString(), eq(false));

      AdminUserResponse response = adminService.rejectInstructor(2);

      assertNotNull(response);
      assertEquals("rejected", response.getAccountStatus());
      verify(userRepository, times(1)).save(pendingInstructor);
      verify(emailService).sendInstructorApprovalEmail("chen@instructor.com", "Dr. Chen", false);
  }
  @Test
  void testGetDashboardStats_WithRevenueData_ReturnsAllMetrics() {
      when(userRepository.countUsersByRole()).thenReturn(List.of(
              new Object[]{"student", 120L},
              new Object[]{"instructor", 15L},
              new Object[]{"admin", 2L}
      ));
      when(courseRepository.countCoursesByStatus()).thenReturn(List.of(
              new Object[]{CourseStatus.PUBLISHED, 10L},
              new Object[]{CourseStatus.DRAFT, 4L}
      ));
      when(enrollmentRepository.count()).thenReturn(350L);
      when(paymentRepository.summarizeSuccessfulPayments())
              .thenReturn(List.<Object[]>of(new Object[]{5L, new BigDecimal("4995.00")}));

      AdminDashboardStatsResponse stats = adminService.getDashboardStats();

      assertEquals(137L, stats.getTotalUsers());
      assertEquals(120L, stats.getUsersByRole().get("student"));
      assertEquals(14L, stats.getTotalCourses());
      assertEquals(10L, stats.getActiveCourses());
      assertEquals(350L, stats.getTotalEnrollments());
      assertTrue(stats.isRevenueAvailable());
      assertEquals(new BigDecimal("4995.00"), stats.getTotalRevenue());
  }

  @Test
  void testGetDashboardStats_NoPaymentData_HidesRevenue() {
      when(userRepository.countUsersByRole()).thenReturn(java.util.Collections.singletonList(new Object[]{"student", 5L}));
      when(courseRepository.countCoursesByStatus()).thenReturn(List.of());
      when(enrollmentRepository.count()).thenReturn(0L);
      when(paymentRepository.summarizeSuccessfulPayments())
              .thenReturn(List.<Object[]>of(new Object[]{0L, BigDecimal.ZERO}));

      AdminDashboardStatsResponse stats = adminService.getDashboardStats();

      assertEquals(5L, stats.getTotalUsers());
      assertFalse(stats.isRevenueAvailable());
      assertNull(stats.getTotalRevenue());
  }

  @Test
  void testGetInstructorPerformance_ReturnsSortedMetrics() {
      when(courseRepository.summarizeCoursesByInstructor()).thenReturn(List.of(
              new Object[]{2, "Dr. Chen", "chen@instructor.com", 3L, 2L},
              new Object[]{4, "Prof. Lee", "lee@instructor.com", 5L, 4L}
      ));
      when(enrollmentRepository.countEnrollmentsByInstructor()).thenReturn(List.of(
              new Object[]{2, 40L},
              new Object[]{4, 100L}
      ));
      when(certificateRepository.countCertificatesByInstructor()).thenReturn(List.of(
              new Object[]{2, 20L},
              new Object[]{4, 50L}
      ));
      when(reviewRepository.summarizeRatingsByInstructor()).thenReturn(List.of(
              new Object[]{2, 4.5, 10L},
              new Object[]{4, 4.8, 25L}
      ));

      List<InstructorPerformanceResponse> list = adminService.getInstructorPerformance("totalEnrollments", "desc");

      assertEquals(2, list.size());
      assertEquals(4, list.get(0).getInstructorId());
      assertEquals(100L, list.get(0).getTotalEnrollments());
      assertEquals(50.0, list.get(0).getCompletionRate());
      assertEquals(4.8, list.get(0).getAverageRating());
  }

  @Test
  void testGetInstructorPerformance_NoEnrollmentsOrReviews_ReturnsNullsGracefully() {
      when(courseRepository.summarizeCoursesByInstructor()).thenReturn(
              java.util.Collections.singletonList(new Object[]{2, "Dr. Chen", "chen@instructor.com", 1L, 0L}));
      when(enrollmentRepository.countEnrollmentsByInstructor()).thenReturn(List.of());
      when(certificateRepository.countCertificatesByInstructor()).thenReturn(List.of());
      when(reviewRepository.summarizeRatingsByInstructor()).thenReturn(List.of());

      List<InstructorPerformanceResponse> list = adminService.getInstructorPerformance("totalCourses", "asc");

      assertEquals(1, list.size());
      assertNull(list.get(0).getCompletionRate());
      assertNull(list.get(0).getAverageRating());
      assertEquals(0L, list.get(0).getTotalReviews());
  }

  @Test
  void testCreateUser_ValidationsTempPasswordEmailAndPerformanceSorts() {
      assertThrows(IllegalArgumentException.class, () -> adminService.createUser(null));
      assertThrows(IllegalArgumentException.class,
              () -> adminService.createUser(new com.olp.dto.AdminCreateUserRequest("  ", "a@test.com", "student", "Pass1234!")));
      assertThrows(IllegalArgumentException.class,
              () -> adminService.createUser(new com.olp.dto.AdminCreateUserRequest("Alice", "  ", "student", "Pass1234!")));
      assertThrows(IllegalArgumentException.class,
              () -> adminService.createUser(new com.olp.dto.AdminCreateUserRequest("Alice", "a@test.com", "admin", "Pass1234!")));

      when(userRepository.existsByEmail("dup@test.com")).thenReturn(true);
      assertThrows(DuplicateEmailException.class,
              () -> adminService.createUser(new com.olp.dto.AdminCreateUserRequest("Alice", "dup@test.com", "student", "Pass1234!")));

      when(userRepository.existsByEmail("short@test.com")).thenReturn(false);
      assertThrows(IllegalArgumentException.class,
              () -> adminService.createUser(new com.olp.dto.AdminCreateUserRequest("Alice", "short@test.com", "student", "1234567")));

      // Blank password triggers 12-char temp password generation & sends email
      when(userRepository.existsByEmail("temp@test.com")).thenReturn(false);
      when(userRepository.save(any(User.class))).thenAnswer(inv -> {
          User saved = inv.getArgument(0);
          saved.setId(55);
          return saved;
      });

      AdminUserResponse created = adminService.createUser(
              new com.olp.dto.AdminCreateUserRequest("New Inst", "  TEMP@Test.com ", "INSTRUCTOR", " "));
      assertEquals(55, created.getId());
      assertEquals("New Inst", created.getName());
      assertEquals("temp@test.com", created.getEmail());
      assertEquals("instructor", created.getRole());
      assertEquals("active", created.getAccountStatus());
      verify(emailService).sendAccountCreatedEmail(eq("temp@test.com"), eq("New Inst"), eq("instructor"),
              argThat(pw -> pw != null && pw.length() == 12));

      // Instructor performance sort branches + null row filtering
      when(courseRepository.summarizeCoursesByInstructor()).thenReturn(java.util.Arrays.asList(
              null,
              new Object[]{2, "Dr. Beta", "beta@olp.com", 2L, 1L},
              new Object[]{3, "Dr. Alpha", "alpha@olp.com", 4L, 3L}
      ));
      when(enrollmentRepository.countEnrollmentsByInstructor()).thenReturn(List.of(
              new Object[]{2, 10L},
              new Object[]{3, 20L}
      ));
      when(certificateRepository.countCertificatesByInstructor()).thenReturn(List.of(
              new Object[]{2, 5L},
              new Object[]{3, 4L}
      ));
      when(reviewRepository.summarizeRatingsByInstructor()).thenReturn(List.of(
              new Object[]{2, 4.0, 0L},
              new Object[]{3, 4.9, 5L}
      ));

      List<InstructorPerformanceResponse> byNameAsc = adminService.getInstructorPerformance("instructorName", "asc");
      assertEquals(2, byNameAsc.size());
      assertEquals("Dr. Alpha", byNameAsc.get(0).getInstructorName());
      assertNull(byNameAsc.get(1).getAverageRating());

      List<InstructorPerformanceResponse> byPubDesc = adminService.getInstructorPerformance("publishedCourses", "desc");
      assertEquals(3, byPubDesc.get(0).getInstructorId());

      List<InstructorPerformanceResponse> byCompAsc = adminService.getInstructorPerformance("completionRate", "asc");
      assertEquals(3, byCompAsc.get(0).getInstructorId()); // 20.0 < 50.0

      List<InstructorPerformanceResponse> byRatingDesc = adminService.getInstructorPerformance("averageRating", "desc");
      assertEquals(2, byRatingDesc.get(0).getInstructorId()); // nullsLast.reversed() puts null first
      assertEquals(3, byRatingDesc.get(1).getInstructorId());
      List<InstructorPerformanceResponse> byRatingAsc = adminService.getInstructorPerformance("averageRating", "asc");
      assertEquals(3, byRatingAsc.get(0).getInstructorId());
      assertEquals(2, byRatingAsc.get(1).getInstructorId());

      // getCourses with null instructor & status covers toAdminCourseResponse branches
      Course orphanCourse = new Course();
      orphanCourse.setId(90);
      orphanCourse.setTitle("Orphan");
      orphanCourse.setStatus((CourseStatus) null);
      orphanCourse.setRejectionReason("Missing video");
      when(courseRepository.findCoursesWithFilters(eq(null), eq(null), any(Pageable.class)))
              .thenReturn(new PageImpl<>(List.of(orphanCourse)));
      PageResponse<AdminCourseResponse> coursePage = adminService.getCourses(null, null, 0, 10, "createdAt", "asc");
      assertEquals(1, coursePage.getContent().size());
      assertNull(coursePage.getContent().get(0).getInstructorId());
      assertNull(coursePage.getContent().get(0).getStatus());
      assertEquals("Missing video", coursePage.getContent().get(0).getRejectionReason());
  }
}
