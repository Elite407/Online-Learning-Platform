package com.olp.nfr;

import com.olp.dto.ScreenShareConsentRequest;
import com.olp.dto.StudentExamDtos.AttemptState;
import com.olp.dto.StudentExamDtos.SavedAnswer;
import com.olp.dto.StudentExamAnswerRequest;
import com.olp.entity.*;
import com.olp.repository.*;
import com.olp.service.ExamActivityLogService;
import com.olp.service.ExamService;
import com.olp.service.StudentExamLifecycleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * NFR-03, NFR-11, NFR-18, NFR-32:
 * Exam auto-save latency, disconnect resumption, monitoring RBAC, and explicit consent verification.
 */
@ExtendWith(MockitoExtension.class)
class NfrExamResilienceAndPrivacyTest {

    @Mock private StudentExamReadRepository examReadRepo;
    @Mock private StudentExamAttemptReadRepository attemptReadRepo;
    @Mock private ExamAttemptAnswerRepository answerRepo;
    @Mock private ExamQuestionRepository examQuestionRepo;
    @Mock private QuestionRepository questionRepo;
    @Mock private ExamService examService;

    @Mock private ExamAttemptRepository examAttemptRepository;
    @Mock private ExamMonitoringLogRepository monitoringLogRepository;
    @Mock private ExamMonitoringConfigRepository monitoringConfigRepository;
    @Mock private CourseInstructorRepository courseInstructorRepository;

    private StudentExamLifecycleService lifecycleService;
    private ExamActivityLogService activityLogService;

    private User student;
    private User otherStudent;
    private User instructor;
    private Exam exam;
    private ExamAttempt activeAttempt;

    @BeforeEach
    void setUp() {
        lifecycleService = new StudentExamLifecycleService(
                examReadRepo, attemptReadRepo, answerRepo, examQuestionRepo, questionRepo, examService);
        activityLogService = new ExamActivityLogService(
                examAttemptRepository, monitoringLogRepository, monitoringConfigRepository,
                examQuestionRepo, courseInstructorRepository);

        student = new User("Sam Student", "sam@olp.com", "hash", "student");
        student.setId(1);
        otherStudent = new User("Other Student", "other@olp.com", "hash", "student");
        otherStudent.setId(2);
        instructor = new User("Prof. Ray", "ray@olp.com", "hash", "instructor");
        instructor.setId(3);

        Course course = new Course();
        course.setId(10);
        course.setTitle("Algorithms");
        course.setDescription("Course desc");
        course.setInstructor(instructor);

        exam = new Exam();
        exam.setId(20);
        exam.setCourse(course);
        exam.setTitle("Midterm");
        exam.setStartWindow(LocalDateTime.now().minusMinutes(10));
        exam.setEndWindow(LocalDateTime.now().plusMinutes(50));
        exam.setDurationMinutes(60);

        activeAttempt = new ExamAttempt();
        activeAttempt.setId(100);
        activeAttempt.setExam(exam);
        activeAttempt.setStudent(student);
        activeAttempt.setStatus("IN_PROGRESS");
        activeAttempt.setStartedAt(LocalDateTime.now().minusMinutes(5));
        activeAttempt.setExpiresAt(LocalDateTime.now().plusMinutes(55));
        activeAttempt.setQuestionOrder("501");
    }

    @Test
    void nfr03AndNfr11_examAutosavePersistsUnderOneSecondAndResumesAfterDisconnect() {
        Question q = new Question();
        q.setId(501);
        when(attemptReadRepo.findLocked(100)).thenReturn(Optional.of(activeAttempt));
        when(questionRepo.findById(501)).thenReturn(Optional.of(q));
        when(answerRepo.findAnswer(100, 501)).thenReturn(Optional.empty());
        when(answerRepo.save(any(ExamAttemptAnswer.class))).thenAnswer(inv -> inv.getArgument(0));

        long startNs = System.nanoTime();
        SavedAnswer saved = lifecycleService.save(student, 100, new StudentExamAnswerRequest(501, "O(n log n)"));
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;

        assertEquals("O(n log n)", saved.answerText());
        assertTrue(elapsedMs < 1000, "Exam auto-save must persist within 1000ms (NFR-03), took " + elapsedMs + "ms");

        // Simulate disconnect & reconnect within remaining window
        AttemptState resumed = lifecycleService.attempt(student, 100);
        assertEquals("IN_PROGRESS", resumed.status());
        assertEquals(100, resumed.attemptId());
    }

    @Test
    void nfr11_expiredAttemptRejectsLateSave() {
        activeAttempt.setStatus("SUBMITTED");
        when(attemptReadRepo.findLocked(100)).thenReturn(Optional.of(activeAttempt));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> lifecycleService.save(student, 100, new StudentExamAnswerRequest(501, "Late")));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void nfr18AndNfr32_screenShareConsentAndMonitoringLogsEnforceOwnershipAndRbac() {
        when(examAttemptRepository.findById(100)).thenReturn(Optional.of(activeAttempt));
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        ScreenShareConsentRequest consentReq = new ScreenShareConsentRequest();
        consentReq.setConsentGiven(true);
        ExamAttempt updated = activityLogService.recordScreenShareConsent(student, 100, consentReq);
        assertTrue(Boolean.TRUE.equals(updated.getScreenShareConsentGiven()));
        verify(monitoringLogRepository).save(any(ExamMonitoringLog.class));

        assertThrows(AccessDeniedException.class,
                () -> activityLogService.recordScreenShareConsent(otherStudent, 100, consentReq));

        assertThrows(AccessDeniedException.class,
                () -> activityLogService.getAttemptLogs(otherStudent, 100));

        when(monitoringLogRepository.findByAttemptIdOrderByTimestampAsc(100)).thenReturn(List.of());
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(10, 3)).thenReturn(true);
        assertDoesNotThrow(() -> activityLogService.getAttemptLogs(instructor, 100));
    }
}
