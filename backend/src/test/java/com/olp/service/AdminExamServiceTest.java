package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminExamServiceTest {

    @Mock private ExamRepository examRepository;
    @Mock private ExamAttemptRepository examAttemptRepository;
    @Mock private ExamAttemptReviewHistoryRepository reviewHistoryRepository;
    @Mock private ExamMonitoringLogService monitoringLogService;
    @Mock private ExamAttemptReviewService attemptReviewService;
    @Mock private AdminAuditService adminAuditService;
    @Mock private NotificationService notificationService;

    private AdminExamService service;
    private User admin;
    private User student;
    private Exam exam;
    private ExamAttempt attempt;

    @BeforeEach
    void setUp() {
        service = new AdminExamService(
                examRepository, examAttemptRepository, reviewHistoryRepository,
                monitoringLogService, attemptReviewService, adminAuditService, notificationService);
        admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);
        student = new User("Bob", "bob@olp.com", "hash", "student", "active");
        student.setId(2);
        User inst = new User("Prof", "prof@olp.com", "hash", "instructor", "active");
        inst.setId(3);
        Course course = new Course(inst, "OS", "Desc", CourseStatus.PUBLISHED);
        course.setId(10);

        exam = new Exam();
        exam.setId(20);
        exam.setTitle("Midterm");
        exam.setCourse(course);
        exam.setStartWindow(LocalDateTime.now().plusDays(1));
        exam.setEndWindow(LocalDateTime.now().plusDays(2));
        exam.setDurationMinutes(60);
        exam.setStatus("SCHEDULED");

        attempt = new ExamAttempt();
        attempt.setId(100);
        attempt.setExam(exam);
        attempt.setStudent(student);
        attempt.setAttemptNumber(1);
        attempt.setStatus("SUBMITTED");
        attempt.setObtainedMarks(new BigDecimal("85.00"));
        attempt.setReviewStatus(ExamAttemptReviewStatus.ESCALATED);
    }

    @Test
    void getExamSchedules_FiltersDeletedCourses() {
        when(examRepository.findAll()).thenReturn(List.of(exam));
        when(examAttemptRepository.findByExamId(20)).thenReturn(List.of(attempt));

        List<AdminExamScheduleResponse> res = service.getExamSchedules(null, "SCHEDULED");
        assertEquals(1, res.size());
        assertEquals(1L, res.get(0).getAttemptCount());
    }

    @Test
    void invalidateExamAttempt_Success() {
        when(examAttemptRepository.findById(100)).thenReturn(Optional.of(attempt));
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminInvalidateAttemptRequest req = new AdminInvalidateAttemptRequest("Confirmed screen-share cheating", null);
        FlaggedAttemptSummaryResponse res = service.invalidateExamAttempt(admin, 100, req);

        assertEquals(ExamAttemptReviewStatus.INVALIDATED, res.getReviewStatus());
        assertEquals("INVALIDATED", attempt.getStatus());
        assertEquals(BigDecimal.ZERO, attempt.getObtainedMarks());
        assertTrue(attempt.getIsLocked());
        verify(reviewHistoryRepository).save(any(ExamAttemptReviewHistory.class));
        verify(notificationService).notify(eq(student), eq("EXAM_ATTEMPT_INVALIDATED"), any(NotificationPayload.class));
    }

    @Test
    void invalidateExamAttempt_AlreadyInvalidated_Throws() {
        attempt.setReviewStatus(ExamAttemptReviewStatus.INVALIDATED);
        when(examAttemptRepository.findById(100)).thenReturn(Optional.of(attempt));

        assertThrows(IllegalArgumentException.class,
                () -> service.invalidateExamAttempt(admin, 100, new AdminInvalidateAttemptRequest("Reason", null)));
    }

    @Test
    void monitoringDelegationsScheduleFiltersAndInvalidationEdgeCases() {
        // Null course / deleted course / status & courseId filters
        Course deletedCourse = new Course(admin, "Old", "Desc", CourseStatus.PUBLISHED);
        deletedCourse.setId(99);
        deletedCourse.setDeleted(true);
        Exam deletedCourseExam = new Exam();
        deletedCourseExam.setId(21);
        deletedCourseExam.setCourse(deletedCourse);
        deletedCourseExam.setStatus("SCHEDULED");

        Exam otherCourseExam = new Exam();
        Course c2 = new Course(admin, "Networks", "Desc", CourseStatus.PUBLISHED);
        c2.setId(11);
        otherCourseExam.setId(22);
        otherCourseExam.setCourse(c2);
        otherCourseExam.setStatus("COMPLETED");

        when(examRepository.findAll()).thenReturn(List.of(deletedCourseExam, otherCourseExam, exam));
        when(examAttemptRepository.findByExamId(20)).thenReturn(List.of(attempt));

        List<AdminExamScheduleResponse> filtered = service.getExamSchedules(10, " ");
        assertEquals(1, filtered.size());
        assertEquals(20, filtered.get(0).getExamId());
        assertEquals(10, filtered.get(0).getCourseId());
        assertTrue(service.getExamSchedules(10, "COMPLETED").isEmpty());

        // Delegations to monitoringLogService & attemptReviewService
        when(monitoringLogService.getExamAttemptMonitoringList(admin, 20, true)).thenReturn(List.of());
        when(monitoringLogService.getAttemptTimeline(admin, 100)).thenReturn(new ExamMonitoringTimelineResponse());
        when(attemptReviewService.getFlaggedAttempts(admin, 10, 20, ExamAttemptReviewStatus.ESCALATED)).thenReturn(List.of());

        assertNotNull(service.getExamMonitoringLogs(admin, 20, true));
        assertNotNull(service.getAttemptTimeline(admin, 100));
        assertNotNull(service.getFlaggedIncidents(admin, 10, 20, ExamAttemptReviewStatus.ESCALATED));

        // Null collaborator checks
        AdminExamService minimal = new AdminExamService(
                examRepository, examAttemptRepository, reviewHistoryRepository, null, null, null, null);
        assertThrows(IllegalStateException.class, () -> minimal.getExamMonitoringLogs(admin, 20, false));
        assertThrows(IllegalStateException.class, () -> minimal.getAttemptTimeline(admin, 100));
        assertThrows(IllegalStateException.class, () -> minimal.getFlaggedIncidents(admin, 10, 20, null));

        // Invalidation validation + already invalidated by status + null optional audit/notif
        assertThrows(IllegalArgumentException.class, () -> minimal.invalidateExamAttempt(admin, 100, null));
        assertThrows(IllegalArgumentException.class, () -> minimal.invalidateExamAttempt(admin, 100, new AdminInvalidateAttemptRequest("  ", null)));
        when(examAttemptRepository.findById(404)).thenReturn(Optional.empty());
        assertThrows(com.olp.exception.ResourceNotFoundException.class,
                () -> minimal.invalidateExamAttempt(admin, 404, new AdminInvalidateAttemptRequest("Cheat", null)));

        attempt.setReviewStatus(ExamAttemptReviewStatus.NONE);
        attempt.setStatus("INVALIDATED");
        when(examAttemptRepository.findById(100)).thenReturn(Optional.of(attempt));
        assertThrows(IllegalArgumentException.class,
                () -> minimal.invalidateExamAttempt(admin, 100, new AdminInvalidateAttemptRequest("Cheat", null)));

        attempt.setStatus("SUBMITTED");
        attempt.setAttemptNumber(2);
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(inv -> inv.getArgument(0));
        FlaggedAttemptSummaryResponse minRes = minimal.invalidateExamAttempt(
                admin, 100, new AdminInvalidateAttemptRequest(" Confirmed cheating ", " "));
        assertEquals("[INVALIDATED] Confirmed cheating", minRes.getReviewNotes());
        assertEquals(20, minRes.getExamId());
        assertEquals("Midterm", minRes.getExamTitle());
        assertEquals(10, minRes.getCourseId());
        assertEquals(2, minRes.getStudentId());
        assertEquals("Bob", minRes.getStudentName());
        assertEquals(1, minRes.getReviewedById());
        assertEquals("Admin", minRes.getReviewedByName());
    }
}
