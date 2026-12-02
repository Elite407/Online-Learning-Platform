package com.olp.controller;

import com.olp.dto.AdminDashboardStatsResponse;
import com.olp.dto.InstructorPerformanceResponse;
import com.olp.dto.AdminRoleAssignRequest;
import com.olp.dto.AdminRoleAssignmentResponse;
import com.olp.dto.AssignCourseInstructorRequest;
import com.olp.dto.AdminUpdateUserRequest;
import org.springframework.http.HttpStatus;
import com.olp.dto.AdminCreateUserRequest;
import com.olp.dto.AdminCourseResponse;
import com.olp.dto.AdminUserResponse;
import com.olp.dto.ApiResponse;
import com.olp.dto.CourseAssociationRequestResponse;
import com.olp.dto.CourseAssociationReviewRequest;
import com.olp.dto.CourseInstructorResponse;
import com.olp.dto.CourseReviewRequest;
import com.olp.dto.InstructorCredentialResponse;
import com.olp.dto.PageResponse;
import com.olp.dto.RejectCourseRequest;
import com.olp.entity.User;
import com.olp.service.AdminService;
import com.olp.service.CourseAssociationService;
import com.olp.service.InstructorMediaService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasAnyRole('admin', 'sub_admin')")
public class AdminController {

    private final AdminService adminService;
    private final InstructorMediaService instructorMediaService;
    private final CourseAssociationService courseAssociationService;

    public AdminController(AdminService adminService) {
        this(adminService, null, null);
    }

    public AdminController(AdminService adminService,
                           InstructorMediaService instructorMediaService) {
        this(adminService, instructorMediaService, null);
    }

    @Autowired
    public AdminController(AdminService adminService,
                           @Autowired(required = false) InstructorMediaService instructorMediaService,
                           @Autowired(required = false) CourseAssociationService courseAssociationService) {
        this.adminService = adminService;
        this.instructorMediaService = instructorMediaService;
        this.courseAssociationService = courseAssociationService;
    }

    /**
     * Get all users with optional filtering and pagination.
     * FR-A02: Account and Access Management
     */
    /**
   * Create a new student or instructor account.
   * FR-A02 (ADM-021)
   */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_USER_MANAGEMENT')")
  @PostMapping("/users")
  public ResponseEntity<AdminUserResponse> createUser(@Valid @RequestBody AdminCreateUserRequest request) {
      AdminUserResponse response = adminService.createUser(request);
      return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }
    /**
   * Update user details (name, email, role except admin promotion).
   * FR-A02 (ADM-022)
   */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_USER_MANAGEMENT')")
  @PutMapping("/users/{id}")
  public ResponseEntity<AdminUserResponse> updateUser(
          @PathVariable Integer id,
          @Valid @RequestBody AdminUpdateUserRequest request) {
      AdminUserResponse response = adminService.updateUser(id, request);
      return ResponseEntity.ok(response);
  }
    /**
   * Assign or reassign an active instructor to a course (FR-A10, ADM-025).
   */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
  @PostMapping("/courses/{courseId:[0-9]+}/instructors")
  public ResponseEntity<CourseInstructorResponse> assignCourseInstructor(
          @PathVariable Integer courseId,
          @Valid @RequestBody AssignCourseInstructorRequest request) {
      CourseInstructorResponse response = adminService.assignCourseInstructor(courseId, request);
      return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  /**
   * Remove a co-instructor from a course (FR-A10, ADM-025).
   */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
  @DeleteMapping("/courses/{courseId:[0-9]+}/instructors/{instructorId:[0-9]+}")
  public ResponseEntity<ApiResponse> removeCourseInstructor(
          @PathVariable Integer courseId,
          @PathVariable Integer instructorId) {
      adminService.removeCourseInstructor(courseId, instructorId);
      return ResponseEntity.ok(new ApiResponse(true, "Instructor removed from course"));
  }
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_USER_MANAGEMENT')")
    @GetMapping("/users")
    public ResponseEntity<PageResponse<AdminUserResponse>> getUsers(
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {

        PageResponse<AdminUserResponse> response = adminService.getUsers(
                role, status, search, page, size, sortBy, sortDir);
        return ResponseEntity.ok(response);
    }

    /**
     * List all pending instructor applications.
     * FR-A03: Verify and approve new instructor registrations
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_INSTRUCTOR_APPROVAL')")
    @GetMapping("/instructors/pending")
    public ResponseEntity<PageResponse<AdminUserResponse>> getPendingInstructors(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        PageResponse<AdminUserResponse> response = adminService.getPendingInstructors(page, size);
        return ResponseEntity.ok(response);
    }

    /**
     * Approve a pending instructor account.
     * FR-A03, FR-I01
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_INSTRUCTOR_APPROVAL')")
    @PutMapping("/instructors/{id}/approve")
    public ResponseEntity<AdminUserResponse> approveInstructor(@PathVariable Integer id) {
        AdminUserResponse response = adminService.approveInstructor(id);
        return ResponseEntity.ok(response);
    }

    /**
     * Reject an instructor application.
     * FR-A03
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_INSTRUCTOR_APPROVAL')")
    @PutMapping("/instructors/{id}/reject")
    public ResponseEntity<AdminUserResponse> rejectInstructor(@PathVariable Integer id) {
        AdminUserResponse response = adminService.rejectInstructor(id);
        return ResponseEntity.ok(response);
    }

    /**
     * Suspend a user account (student or instructor).
     * FR-A02
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_USER_MANAGEMENT')")
    @PutMapping("/users/{id}/suspend")
    public ResponseEntity<AdminUserResponse> suspendUser(@PathVariable Integer id) {
        AdminUserResponse response = adminService.suspendUser(id);
        return ResponseEntity.ok(response);
    }

    /**
     * Reactivate a suspended user account.
     * FR-A02
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_USER_MANAGEMENT')")
    @PutMapping("/users/{id}/activate")
    public ResponseEntity<AdminUserResponse> activateUser(@PathVariable Integer id) {
        AdminUserResponse response = adminService.activateUser(id);
        return ResponseEntity.ok(response);
    }


    /**
     * Trigger a password reset / account recovery email for a user.
     * FR-A05 (ADM-023)
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_USER_MANAGEMENT')")
    @PostMapping("/users/{id}/password-reset")
    public ResponseEntity<ApiResponse> triggerPasswordReset(@PathVariable Integer id) {
        ApiResponse response = adminService.triggerPasswordReset(id);
        return ResponseEntity.ok(response);
    }

    /**
     * Archive a published or draft course (hides from catalog, retains data and enrollments).
     * FR-A08 (ADM-024)
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
    @PutMapping("/courses/{id}/archive")
    public ResponseEntity<AdminCourseResponse> archiveCourse(@PathVariable Integer id) {
        AdminCourseResponse response = adminService.archiveCourse(id);
        return ResponseEntity.ok(response);
    }
    /**
     * Permanently delete a user account.
     * FR-A02
     */

    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_USER_MANAGEMENT')")
    @DeleteMapping("/users/{id}")
    public ResponseEntity<ApiResponse> deleteUser(@PathVariable Integer id) {
        adminService.deleteUser(id);
        return ResponseEntity.ok(new ApiResponse(true, "User deleted successfully"));
    }

    // =========================================================================
    // COURSE GOVERNANCE & MODERATION (Features 15, 16, 17)
    // =========================================================================

    /**
     * View master list of all courses with status and search filters.
     * FR-A09: Master course directory
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
    @GetMapping("/courses")
    public ResponseEntity<PageResponse<AdminCourseResponse>> getCourses(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {

        PageResponse<AdminCourseResponse> response = adminService.getCourses(
                status, search, page, size, sortBy, sortDir);
        return ResponseEntity.ok(response);
    }

    /**
     * List all courses currently awaiting admin approval (status = 'pending_review').
     * FR-A06: Course review queue
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
    @GetMapping("/courses/pending")
    public ResponseEntity<PageResponse<AdminCourseResponse>> getPendingCourses(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        PageResponse<AdminCourseResponse> response = adminService.getPendingCourses(page, size);
        return ResponseEntity.ok(response);
    }

    /**
     * Approve a submitted course (publishes it to the catalog).
     * FR-A07: Approve course
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
    @PutMapping("/courses/{id}/approve")
    public ResponseEntity<AdminCourseResponse> approveCourse(@PathVariable Integer id) {
        AdminCourseResponse response = adminService.approveCourse(id);
        return ResponseEntity.ok(response);
    }

    /**
     * Reject a submitted course with reasons provided to instructor.
     * FR-A07: Reject course with feedback
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
    @PutMapping("/courses/{id}/reject")
    public ResponseEntity<AdminCourseResponse> rejectCourse(
            @PathVariable Integer id,
            @Valid @RequestBody RejectCourseRequest request) {

        AdminCourseResponse response = adminService.rejectCourse(id, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Request changes on a submitted course with reasons/comments provided to the instructor.
     * FR-I71, FR-A07: Request changes on course
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
    @PutMapping("/courses/{id}/request-changes")
    public ResponseEntity<AdminCourseResponse> requestChanges(
            @PathVariable Integer id,
            @RequestBody(required = false) CourseReviewRequest request) {

        AdminCourseResponse response = adminService.requestChanges(id, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Emergency unpublish of a live course (reverts status to 'draft').
     * FR-A08: Unpublish live course
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
    @PutMapping("/courses/{id}/unpublish")
    public ResponseEntity<AdminCourseResponse> unpublishCourse(@PathVariable Integer id) {
        AdminCourseResponse response = adminService.unpublishCourse(id);
        return ResponseEntity.ok(response);
    }

    /**
     * Permanently remove a course from the platform.
     * FR-A08: Remove course
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
    @DeleteMapping("/courses/{id}")
    public ResponseEntity<ApiResponse> deleteCourse(@PathVariable Integer id) {
        adminService.deleteCourse(id);
        return ResponseEntity.ok(new ApiResponse(true, "Course deleted successfully"));
    }

    /**
     * View credential verification documents uploaded by an instructor.
     * FR-A03, FR-I04: Admin credentials verification
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_INSTRUCTOR_APPROVAL')")
    @GetMapping("/instructors/{instructorId:[0-9]+}/credentials")
    public ResponseEntity<List<InstructorCredentialResponse>> getInstructorCredentials(
            @PathVariable Integer instructorId) {
        if (instructorMediaService == null) {
            throw new IllegalStateException("InstructorMediaService is not configured");
        }
        List<InstructorCredentialResponse> response = instructorMediaService.getCredentialsForAdmin(instructorId);
        return ResponseEntity.ok(response);
    }

    // =========================================================================
    // COURSE ASSOCIATION REQUEST GOVERNANCE (FR-I58, FR-A10)
    // =========================================================================

    /**
     * List instructor course association requests, optionally filtered by status.
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
    @GetMapping("/association-requests")
    public ResponseEntity<List<CourseAssociationRequestResponse>> getAssociationRequests(
            @RequestParam(required = false) String status,
            Authentication authentication) {
        if (courseAssociationService == null) {
            throw new IllegalStateException("CourseAssociationService is not configured");
        }
        User adminUser = courseAssociationService.resolveUser(authentication);
        List<CourseAssociationRequestResponse> response =
                courseAssociationService.getRequestsForAdmin(adminUser, status);
        return ResponseEntity.ok(response);
    }

    /**
     * Approve an instructor's request to join a course as co-instructor and notify them.
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
    @PutMapping("/association-requests/{requestId}/approve")
    public ResponseEntity<CourseAssociationRequestResponse> approveAssociationRequest(
            @PathVariable Integer requestId,
            @Valid @RequestBody(required = false) CourseAssociationReviewRequest request,
            Authentication authentication) {
        if (courseAssociationService == null) {
            throw new IllegalStateException("CourseAssociationService is not configured");
        }
        User adminUser = courseAssociationService.resolveUser(authentication);
        CourseAssociationRequestResponse response =
                courseAssociationService.approveRequest(adminUser, requestId, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Reject an instructor's request to join a course and notify them.
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
    @PutMapping("/association-requests/{requestId}/reject")
    public ResponseEntity<CourseAssociationRequestResponse> rejectAssociationRequest(
            @PathVariable Integer requestId,
            @Valid @RequestBody(required = false) CourseAssociationReviewRequest request,
            Authentication authentication) {
        if (courseAssociationService == null) {
            throw new IllegalStateException("CourseAssociationService is not configured");
        }
        User adminUser = courseAssociationService.resolveUser(authentication);
        CourseAssociationRequestResponse response =
                courseAssociationService.rejectRequest(adminUser, requestId, request);
        return ResponseEntity.ok(response);
    }

    /**
     * List all instructors associated with a specific course (OWNER and CO_INSTRUCTORs) (FR-I59).
     */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_COURSE_MODERATION')")
    @GetMapping("/courses/{courseId:[0-9]+}/instructors")
    public ResponseEntity<List<CourseInstructorResponse>> getCourseInstructors(
            @PathVariable Integer courseId,
            Authentication authentication) {
        if (courseAssociationService == null) {
            throw new IllegalStateException("CourseAssociationService is not configured");
        }
        User adminUser = courseAssociationService.resolveUser(authentication);
        List<CourseInstructorResponse> response =
                courseAssociationService.getCourseInstructorsForAdmin(adminUser, courseId);
        return ResponseEntity.ok(response);
    }
    /**
   * Platform statistics dashboard (FR-A20, ADM-026).
   */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_ANALYTICS_VIEW')")
  @GetMapping("/dashboard/stats")
  public ResponseEntity<AdminDashboardStatsResponse> getDashboardStats() {
      return ResponseEntity.ok(adminService.getDashboardStats());
  }
  /**
   * Per-instructor performance metrics across all their courses (FR-A22, ADM-029).
   */
    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_ANALYTICS_VIEW')")
  @GetMapping("/dashboard/instructors")
  public ResponseEntity<List<InstructorPerformanceResponse>> getInstructorPerformance(
          @RequestParam(defaultValue = "totalEnrollments") String sortBy,
          @RequestParam(defaultValue = "desc") String sortDir) {
      return ResponseEntity.ok(adminService.getInstructorPerformance(sortBy, sortDir));
  }

    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_ROLE_MANAGEMENT')")
    @GetMapping("/roles")
    public ResponseEntity<List<AdminRoleAssignmentResponse>> getAdminRoleAssignments() {
        return ResponseEntity.ok(adminService.getAdminRoleAssignments());
    }

    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_ROLE_MANAGEMENT')")
    @PostMapping("/roles/assign")
    public ResponseEntity<AdminRoleAssignmentResponse> assignAdminRole(
            @Valid @RequestBody AdminRoleAssignRequest request,
            Authentication authentication) {
        User actingAdmin = (authentication != null && authentication.getPrincipal() instanceof User u) ? u : null;
        return ResponseEntity.ok(adminService.assignAdminRole(request, actingAdmin));
    }

    @PreAuthorize("hasRole('admin') or hasAuthority('PERM_ROLE_MANAGEMENT')")
    @DeleteMapping("/roles/{userId:[0-9]+}")
    public ResponseEntity<AdminRoleAssignmentResponse> revokeAdminRole(@PathVariable Integer userId) {
        return ResponseEntity.ok(adminService.revokeAdminRole(userId));
    }
}