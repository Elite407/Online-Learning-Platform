package com.olp.controller;

import com.olp.dto.AdminDashboardStatsResponse;
import com.olp.dto.InstructorPerformanceResponse;
import java.math.BigDecimal;
import java.util.Map;
import com.olp.dto.AssignCourseInstructorRequest;
import com.olp.dto.CourseInstructorResponse;
import com.olp.dto.ApiResponse;
import com.olp.dto.AdminUpdateUserRequest;
import com.olp.dto.AdminCreateUserRequest;
import com.olp.dto.AdminCourseResponse;
import com.olp.dto.AdminUserResponse;
import com.olp.dto.CourseReviewRequest;
import com.olp.dto.PageResponse;
import com.olp.dto.RejectCourseRequest;
import com.olp.service.AdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminControllerTest {

    @Mock
    private AdminService adminService;

    @InjectMocks
    private AdminController adminController;

    private AdminUserResponse sampleAdminResponse;
    private AdminCourseResponse sampleCourseResponse;

    @BeforeEach
    void setUp() {
        sampleAdminResponse = new AdminUserResponse(
                1, "Test User", "test@olp.com", "instructor", "pending", LocalDateTime.now()
        );
        sampleCourseResponse = new AdminCourseResponse(
                10, "Spring Boot", "Desc", 2, "Dr. Chen", "chen@olp.com", "pending_review", null, LocalDateTime.now()
        );
    }

    @Test
  void testCreateUser_Returns201() {
      AdminCreateUserRequest req = new AdminCreateUserRequest("Test User", "test@olp.com", "instructor", null);
      when(adminService.createUser(req)).thenReturn(sampleAdminResponse);

      ResponseEntity<AdminUserResponse> response = adminController.createUser(req);

      assertNotNull(response);
      assertEquals(201, response.getStatusCode().value());
      assertEquals("test@olp.com", Objects.requireNonNull(response.getBody()).getEmail());
      verify(adminService, times(1)).createUser(req);
  }
     @Test
  void testUpdateUser_Returns200() {
      AdminUpdateUserRequest req = new AdminUpdateUserRequest("Updated Name", "updated@olp.com", "instructor");
      when(adminService.updateUser(1, req)).thenReturn(sampleAdminResponse);

      ResponseEntity<AdminUserResponse> response = adminController.updateUser(1, req);

      assertNotNull(response);
      assertEquals(200, response.getStatusCode().value());
      verify(adminService, times(1)).updateUser(1, req);
  }
    @Test
  void testTriggerPasswordReset_Returns200() {
      when(adminService.triggerPasswordReset(1))
              .thenReturn(new ApiResponse(true, "Password reset email sent to test@olp.com"));

      ResponseEntity<ApiResponse> response = adminController.triggerPasswordReset(1);

      assertNotNull(response);
      assertEquals(200, response.getStatusCode().value());
      assertTrue(Objects.requireNonNull(response.getBody()).isSuccess());
      verify(adminService, times(1)).triggerPasswordReset(1);
  }
    @Test
  void testAssignCourseInstructor_Returns201() {
      AssignCourseInstructorRequest req = new AssignCourseInstructorRequest(20, "CO_INSTRUCTOR");
      CourseInstructorResponse expected = new CourseInstructorResponse();
      expected.setInstructorId(20);
      when(adminService.assignCourseInstructor(10, req)).thenReturn(expected);

      ResponseEntity<CourseInstructorResponse> response = adminController.assignCourseInstructor(10, req);

      assertEquals(201, response.getStatusCode().value());
      assertEquals(20, Objects.requireNonNull(response.getBody()).getInstructorId());
      verify(adminService).assignCourseInstructor(10, req);
  }

  @Test
  void testRemoveCourseInstructor_Returns200() {
      doNothing().when(adminService).removeCourseInstructor(10, 20);

      ResponseEntity<ApiResponse> response = adminController.removeCourseInstructor(10, 20);

      assertEquals(200, response.getStatusCode().value());
      assertTrue(Objects.requireNonNull(response.getBody()).isSuccess());
      verify(adminService).removeCourseInstructor(10, 20);
  }
    @Test
    void testGetUsers() {
        PageResponse<AdminUserResponse> pageResponse = new PageResponse<>(
                List.of(sampleAdminResponse), 0, 10, 1, 1, true
        );
        when(adminService.getUsers(any(), any(), any(), anyInt(), anyInt(), anyString(), anyString()))
                .thenReturn(pageResponse);

        ResponseEntity<PageResponse<AdminUserResponse>> response = adminController.getUsers(
                "instructor", "pending", "test", 0, 10, "createdAt", "desc"
        );

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, Objects.requireNonNull(response.getBody()).getContent().size());
    }

    @Test
    void testGetPendingInstructors() {
        PageResponse<AdminUserResponse> pageResponse = new PageResponse<>(
                List.of(sampleAdminResponse), 0, 10, 1, 1, true
        );
        when(adminService.getPendingInstructors(0, 10)).thenReturn(pageResponse);

        ResponseEntity<PageResponse<AdminUserResponse>> response = adminController.getPendingInstructors(0, 10);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, Objects.requireNonNull(response.getBody()).getContent().size());
    }

    @Test
    void testApproveInstructor() {
        sampleAdminResponse.setAccountStatus("active");
        when(adminService.approveInstructor(1)).thenReturn(sampleAdminResponse);

        ResponseEntity<AdminUserResponse> response = adminController.approveInstructor(1);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("active", Objects.requireNonNull(response.getBody()).getAccountStatus());
    }

    @Test
    void testRejectInstructor() {
        sampleAdminResponse.setAccountStatus("rejected");
        when(adminService.rejectInstructor(1)).thenReturn(sampleAdminResponse);

        ResponseEntity<AdminUserResponse> response = adminController.rejectInstructor(1);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("rejected", Objects.requireNonNull(response.getBody()).getAccountStatus());
    }

    @Test
    void testSuspendUser() {
        sampleAdminResponse.setAccountStatus("suspended");
        when(adminService.suspendUser(1)).thenReturn(sampleAdminResponse);

        ResponseEntity<AdminUserResponse> response = adminController.suspendUser(1);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("suspended", Objects.requireNonNull(response.getBody()).getAccountStatus());
    }

    @Test
    void testActivateUser() {
        sampleAdminResponse.setAccountStatus("active");
        when(adminService.activateUser(1)).thenReturn(sampleAdminResponse);

        ResponseEntity<AdminUserResponse> response = adminController.activateUser(1);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("active", Objects.requireNonNull(response.getBody()).getAccountStatus());
    }

    @Test
    void testDeleteUser() {
        doNothing().when(adminService).deleteUser(1);

        var response = adminController.deleteUser(1);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertTrue(Objects.requireNonNull(response.getBody()).isSuccess());
        verify(adminService, times(1)).deleteUser(1);
    }

    @Test
    void testGetCourses() {
        PageResponse<AdminCourseResponse> pageResponse = new PageResponse<>(
                List.of(sampleCourseResponse), 0, 10, 1, 1, true
        );
        when(adminService.getCourses(any(), any(), anyInt(), anyInt(), anyString(), anyString()))
                .thenReturn(pageResponse);

        ResponseEntity<PageResponse<AdminCourseResponse>> response = adminController.getCourses(
                "pending_review", "Spring", 0, 10, "createdAt", "desc"
        );

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, Objects.requireNonNull(response.getBody()).getContent().size());
    }

    @Test
    void testGetPendingCourses() {
        PageResponse<AdminCourseResponse> pageResponse = new PageResponse<>(
                List.of(sampleCourseResponse), 0, 10, 1, 1, true
        );
        when(adminService.getPendingCourses(0, 10)).thenReturn(pageResponse);

        ResponseEntity<PageResponse<AdminCourseResponse>> response = adminController.getPendingCourses(0, 10);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals(1, Objects.requireNonNull(response.getBody()).getContent().size());
    }

    @Test
    void testApproveCourse() {
        sampleCourseResponse.setStatus("published");
        when(adminService.approveCourse(10)).thenReturn(sampleCourseResponse);

        ResponseEntity<AdminCourseResponse> response = adminController.approveCourse(10);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("published", Objects.requireNonNull(response.getBody()).getStatus());
    }

    @Test
    void testRejectCourse() {
        sampleCourseResponse.setStatus("rejected");
        sampleCourseResponse.setRejectionReason("Audio quality needs improvement");
        RejectCourseRequest request = new RejectCourseRequest("Audio quality needs improvement");
        when(adminService.rejectCourse(eq(10), any(RejectCourseRequest.class))).thenReturn(sampleCourseResponse);

        ResponseEntity<AdminCourseResponse> response = adminController.rejectCourse(10, request);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("rejected", Objects.requireNonNull(response.getBody()).getStatus());
        assertEquals("Audio quality needs improvement", Objects.requireNonNull(response.getBody()).getRejectionReason());
    }

    @Test
    void testRequestChanges() {
        sampleCourseResponse.setStatus("changes_requested");
        sampleCourseResponse.setRejectionReason("Add exercise links");
        CourseReviewRequest request = new CourseReviewRequest("Add exercise links");
        when(adminService.requestChanges(eq(10), any(CourseReviewRequest.class))).thenReturn(sampleCourseResponse);

        ResponseEntity<AdminCourseResponse> response = adminController.requestChanges(10, request);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("changes_requested", Objects.requireNonNull(response.getBody()).getStatus());
        assertEquals("Add exercise links", Objects.requireNonNull(response.getBody()).getRejectionReason());
        verify(adminService).requestChanges(eq(10), any(CourseReviewRequest.class));
    }

    @Test
    void testUnpublishCourse() {
        sampleCourseResponse.setStatus("draft");
        when(adminService.unpublishCourse(10)).thenReturn(sampleCourseResponse);

        ResponseEntity<AdminCourseResponse> response = adminController.unpublishCourse(10);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("draft", Objects.requireNonNull(response.getBody()).getStatus());
    }

    @Test
    void testArchiveCourse_Returns200() {
        sampleCourseResponse.setStatus("archived");
        when(adminService.archiveCourse(10)).thenReturn(sampleCourseResponse);

        ResponseEntity<AdminCourseResponse> response = adminController.archiveCourse(10);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals("archived", Objects.requireNonNull(response.getBody()).getStatus());
        verify(adminService, times(1)).archiveCourse(10);
    }
    @Test
    void testDeleteCourse() {
        doNothing().when(adminService).deleteCourse(10);

        var response = adminController.deleteCourse(10);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertTrue(Objects.requireNonNull(response.getBody()).isSuccess());
        verify(adminService, times(1)).deleteCourse(10);
    }
    @Test
  void testGetDashboardStats_Returns200() {
      AdminDashboardStatsResponse stats = new AdminDashboardStatsResponse(
              10L, Map.of("student", 8L, "instructor", 2L),
              4L, 3L, Map.of("PUBLISHED", 3L, "DRAFT", 1L),
              25L, true, new BigDecimal("999.00"));
      when(adminService.getDashboardStats()).thenReturn(stats);

      ResponseEntity<AdminDashboardStatsResponse> response = adminController.getDashboardStats();

      assertEquals(200, response.getStatusCode().value());
      assertEquals(10L, Objects.requireNonNull(response.getBody()).getTotalUsers());
      verify(adminService).getDashboardStats();
  }
  @Test
  void testGetInstructorPerformance_Returns200() {
      InstructorPerformanceResponse metric = new InstructorPerformanceResponse(
              2, "Dr. Chen", "chen@instructor.com", 3L, 2L, 40L, 50.0, 4.5, 10L);
      when(adminService.getInstructorPerformance("totalEnrollments", "desc")).thenReturn(List.of(metric));

      ResponseEntity<List<InstructorPerformanceResponse>> response =
              adminController.getInstructorPerformance("totalEnrollments", "desc");

      assertEquals(200, response.getStatusCode().value());
      assertEquals(1, Objects.requireNonNull(response.getBody()).size());
      verify(adminService).getInstructorPerformance("totalEnrollments", "desc");
  }
}
