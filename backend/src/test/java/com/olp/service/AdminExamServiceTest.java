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
}
