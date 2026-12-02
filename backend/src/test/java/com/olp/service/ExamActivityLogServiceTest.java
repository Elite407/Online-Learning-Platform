package com.olp.service;

import com.olp.dto.ExamMonitoringEventRequest;
import com.olp.dto.ExamMonitoringEventResponse;
import com.olp.dto.ExamMonitoringLogDto;
import com.olp.dto.ExamQuestionItemDto;
import com.olp.dto.ScreenShareConsentRequest;
import com.olp.entity.Course;
import com.olp.entity.Exam;
import com.olp.entity.ExamAttempt;
import com.olp.entity.ExamMonitoringConfig;
import com.olp.entity.ExamMonitoringLog;
import com.olp.entity.ExamQuestion;
import com.olp.entity.Question;
import com.olp.entity.QuestionType;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.ExamAttemptRepository;
import com.olp.repository.ExamMonitoringConfigRepository;
import com.olp.repository.ExamMonitoringLogRepository;
import com.olp.repository.ExamQuestionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExamActivityLogServiceTest {

    @Mock
    private ExamMonitoringLogRepository examMonitoringLogRepository;

    @Mock
    private ExamAttemptRepository examAttemptRepository;

    @Mock
    private ExamMonitoringConfigRepository monitoringConfigRepository;

    @Mock
    private ExamQuestionRepository examQuestionRepository;

    @Mock
    private CourseInstructorRepository courseInstructorRepository;

    @InjectMocks
    private ExamActivityLogService examActivityLogService;

    private User student;
    private Exam exam;
    private ExamAttempt attempt;

    @BeforeEach
    void setUp() {
        student = new User();
        student.setId(101);
        student.setEmail("student@example.com");

        Course course = new Course();
        course.setId(10);

        exam = new Exam();
        exam.setId(201);
        exam.setTitle("Midterm Exam");
        exam.setCourse(course);

        attempt = new ExamAttempt(exam, student, 1, LocalDateTime.now(), LocalDateTime.now().plusHours(1));
        attempt.setId(301);
    }

    @Test
    void testRecordMonitoringEvent_TabSwitch_Success() {
        when(examAttemptRepository.findById(301)).thenReturn(Optional.of(attempt));
        when(examMonitoringLogRepository.save(any(ExamMonitoringLog.class))).thenAnswer(i -> {
            ExamMonitoringLog log = i.getArgument(0);
            log.setId(1);
            return log;
        });

        ExamMonitoringEventRequest request = new ExamMonitoringEventRequest();
        request.setEventType("TAB_SWITCH");
        request.setDurationSeconds(5);
        request.setDetails("Left exam tab");

        ExamMonitoringEventResponse response = examActivityLogService.recordMonitoringEvent(student, 301, request);

        assertNotNull(response);
        assertEquals("TAB_SWITCH", response.getEventType());
        assertEquals(1, attempt.getTabSwitchCount());
        verify(examAttemptRepository).save(attempt);
        verify(examMonitoringLogRepository).save(any(ExamMonitoringLog.class));
    }

    @Test
    void testRecordMonitoringEvent_FullscreenExit_Success() {
        when(examAttemptRepository.findById(301)).thenReturn(Optional.of(attempt));
        when(examMonitoringLogRepository.save(any(ExamMonitoringLog.class))).thenAnswer(i -> {
            ExamMonitoringLog log = i.getArgument(0);
            log.setId(2);
            return log;
        });

        ExamMonitoringEventRequest request = new ExamMonitoringEventRequest();
        request.setEventType("FULLSCREEN_EXIT");
        request.setDurationSeconds(3);

        ExamMonitoringEventResponse response = examActivityLogService.recordMonitoringEvent(student, 301, request);

        assertNotNull(response);
        assertEquals(1, attempt.getFullscreenExitCount());
        verify(examAttemptRepository).save(attempt);
    }

    @Test
    void testRecordMonitoringEvent_UnauthorizedUser_ThrowsAccessDenied() {
        User otherStudent = new User();
        otherStudent.setId(999);

        when(examAttemptRepository.findById(301)).thenReturn(Optional.of(attempt));

        ExamMonitoringEventRequest request = new ExamMonitoringEventRequest();
        request.setEventType("WINDOW_BLUR");

        assertThrows(AccessDeniedException.class, () ->
                examActivityLogService.recordMonitoringEvent(otherStudent, 301, request)
        );
    }

    @Test
    void testRecordMonitoringEvent_AttemptNotFound_ThrowsResourceNotFound() {
        when(examAttemptRepository.findById(999)).thenReturn(Optional.empty());

        ExamMonitoringEventRequest request = new ExamMonitoringEventRequest();
        request.setEventType("TAB_SWITCH");

        assertThrows(ResourceNotFoundException.class, () ->
                examActivityLogService.recordMonitoringEvent(student, 999, request)
        );
    }

    @Test
    void testRecordScreenShareConsent_Success() {
        when(examAttemptRepository.findById(301)).thenReturn(Optional.of(attempt));
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(i -> i.getArgument(0));

        ScreenShareConsentRequest request = new ScreenShareConsentRequest(true);
        ExamAttempt updated = examActivityLogService.recordScreenShareConsent(student, 301, request);

        assertTrue(updated.getScreenShareConsentGiven());
        assertNotNull(updated.getScreenShareConsentAt());
        verify(examAttemptRepository).save(attempt);
        verify(examMonitoringLogRepository).save(any(ExamMonitoringLog.class));
    }

    @Test
    void testGetAttemptLogs_Success() {
        when(examAttemptRepository.findById(301)).thenReturn(Optional.of(attempt));

        ExamMonitoringLog log1 = new ExamMonitoringLog(attempt, student, exam, "TAB_SWITCH", LocalDateTime.now(), 2, "Tab lost", "WARN", "FOCUS_CHECK");
        log1.setId(10);
        when(examMonitoringLogRepository.findByAttemptIdOrderByTimestampAsc(301)).thenReturn(List.of(log1));

        List<ExamMonitoringLogDto> logs = examActivityLogService.getAttemptLogs(student, 301);

        assertNotNull(logs);
        assertEquals(1, logs.size());
        assertEquals("TAB_SWITCH", logs.get(0).getEventType());
    }

    @Test
    void testMonitoringViolationsScreenShareAndPermutedStudentQuestions() {
        ExamMonitoringConfig cfg = new ExamMonitoringConfig();
        cfg.setTabSwitchDetection(true);
        cfg.setTabSwitchLimit(2);
        cfg.setRequireFullscreen(true);
        cfg.setFullscreenExitLimit(2);

        attempt.setTabSwitchCount(1);
        attempt.setFullscreenExitCount(1);
        when(examAttemptRepository.findById(301)).thenReturn(Optional.of(attempt));
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(inv -> inv.getArgument(0));
        when(monitoringConfigRepository.findByExamId(201)).thenReturn(Optional.of(cfg));
        when(examMonitoringLogRepository.save(any())).thenAnswer(inv -> {
            ExamMonitoringLog l = inv.getArgument(0);
            l.setId(77);
            return l;
        });

        // Reaching exact limit (2 == 2) triggers VIOLATION & appends flag
        ExamMonitoringEventRequest tabReq = new ExamMonitoringEventRequest();
        tabReq.setEventType("window_blur");
        tabReq.setDurationSeconds(-5);
        ExamMonitoringEventResponse tabResp = examActivityLogService.recordMonitoringEvent(student, 301, tabReq);
        assertEquals("VIOLATION", tabResp.getSeverity());
        assertEquals("TAB_SWITCH_LIMIT_EXCEEDED", tabResp.getRuleTriggered());
        assertTrue(tabResp.getRequiresAction());
        assertEquals(0, tabResp.getDurationSeconds());
        assertEquals(2, tabResp.getMaxTabSwitches());
        assertTrue(attempt.getMonitoringFlags().contains("FLAG_TAB_SWITCH_EXCEEDED"));

        // Duplicate violation does not duplicate flag; fullscreen exit hits violation too
        ExamMonitoringEventRequest fsReq = new ExamMonitoringEventRequest();
        fsReq.setEventType("FULLSCREEN_EXIT");
        ExamMonitoringEventResponse fsResp = examActivityLogService.recordMonitoringEvent(student, 301, fsReq);
        assertEquals("VIOLATION", fsResp.getSeverity());
        assertEquals("FULLSCREEN_EXIT_LIMIT_EXCEEDED", fsResp.getRuleTriggered());
        assertTrue(attempt.getMonitoringFlags().contains("FLAG_FULLSCREEN_EXITS_EXCEEDED"));

        // Screen share start, stop, terminated + consent false
        ExamMonitoringEventRequest startReq = new ExamMonitoringEventRequest();
        startReq.setEventType("SCREEN_SHARE_START");
        assertTrue(examActivityLogService.recordMonitoringEvent(student, 301, startReq).getScreenShareActive());

        ExamMonitoringEventRequest stopReq = new ExamMonitoringEventRequest();
        stopReq.setEventType("SCREEN_SHARE_STOP");
        ExamMonitoringEventResponse stopResp = examActivityLogService.recordMonitoringEvent(student, 301, stopReq);
        assertEquals("WARNING", stopResp.getSeverity());
        assertFalse(stopResp.getScreenShareActive());

        ExamMonitoringEventRequest termReq = new ExamMonitoringEventRequest();
        termReq.setEventType("SCREEN_SHARE_TERMINATED");
        ExamMonitoringEventResponse termResp = examActivityLogService.recordMonitoringEvent(student, 301, termReq);
        assertEquals("VIOLATION", termResp.getSeverity());
        assertTrue(attempt.getMonitoringFlags().contains("FLAG_SCREEN_SHARE_TERMINATED"));

        assertFalse(examActivityLogService.recordScreenShareConsent(student, 301, new ScreenShareConsentRequest(false))
                .getScreenShareConsentGiven());

        // Instructor access + stranger denied on getAttemptLogs
        User inst = new User("Inst", "i@olp.test", "hash", "instructor");
        inst.setId(55);
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(10, 55)).thenReturn(true);
        assertDoesNotThrow(() -> examActivityLogService.getAttemptLogs(inst, 301));

        User outsider = new User("Out", "o@olp.test", "hash", "instructor");
        outsider.setId(56);
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(10, 56)).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> examActivityLogService.getAttemptLogs(outsider, 301));
        assertThrows(InvalidCredentialsException.class, () -> examActivityLogService.getAttemptLogs(null, 301));

        // getStudentAttemptQuestions: permuted order & option permutation vs natural order
        Question q1 = new Question();
        q1.setId(11);
        q1.setQuestionText("First");
        q1.setQuestionType(QuestionType.MULTIPLE_CHOICE);
        q1.setOptionsJson("[\"A\",\"B\",\"C\"]");
        Question q2 = new Question();
        q2.setId(12);
        q2.setQuestionText("Second");
        q2.setQuestionType(QuestionType.TRUE_FALSE);
        q2.setOptionsJson("[\"True\",\"False\"]");

        ExamQuestion eq1 = new ExamQuestion();
        eq1.setId(1001);
        eq1.setExam(exam);
        eq1.setQuestion(q1);
        eq1.setOrderIndex(1);
        eq1.setMarks(new BigDecimal("5.00"));
        ExamQuestion eq2 = new ExamQuestion();
        eq2.setId(1002);
        eq2.setExam(exam);
        eq2.setQuestion(q2);
        eq2.setOrderIndex(2);
        eq2.setMarks(new BigDecimal("3.00"));

        when(examQuestionRepository.findByExamIdOrderByOrderIndexAsc(201)).thenReturn(List.of(eq1, eq2));
        attempt.setQuestionOrder("12,11");
        attempt.setOptionShuffleMap("{\"11\":[2,0,1]}");
        List<ExamQuestionItemDto> permuted = examActivityLogService.getStudentAttemptQuestions(student, 301);
        assertEquals(2, permuted.size());
        assertEquals(12, permuted.get(0).getQuestionId());
        assertEquals(1, permuted.get(0).getOrderIndex());
        assertEquals("[\"C\",\"A\",\"B\"]", permuted.get(1).getOptionsJson());

        attempt.setQuestionOrder(null);
        List<ExamQuestionItemDto> ordered = examActivityLogService.getStudentAttemptQuestions(student, 301);
        assertEquals(11, ordered.get(0).getQuestionId());
    }
}
