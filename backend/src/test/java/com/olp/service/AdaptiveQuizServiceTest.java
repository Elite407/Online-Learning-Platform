package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdaptiveQuizServiceTest {

    @Mock private AdaptiveQuizSessionRepository sessionRepository;
    @Mock private AdaptiveServedQuestionRepository servedRepository;
    @Mock private QuestionRepository questionRepository;
    @Mock private QuestionStatsRepository questionStatsRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private QuizRepository quizRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private QuizAttemptAnswerRepository quizAttemptAnswerRepository;
    @Mock private AutoGradingService autoGradingService;
    @Mock private MasteryService masteryService;

    @InjectMocks
    private AdaptiveQuizService adaptiveQuizService;

    private User student;
    private Course course;
    private AdaptiveQuizSession session;
    private Subtopic s1;
    private Subtopic s2;

    @BeforeEach
    void setUp() {
        student = new User("Alice", "alice@olp.com", "hash", "student", "active");
        student.setId(1);
        course = new Course();
        course.setId(10);

        s1 = new Subtopic(course, null, "Pointers", "pointers");
        s1.setId(100);
        s2 = new Subtopic(course, null, "Recursion", "recursion");
        s2.setId(101);

        session = new AdaptiveQuizSession();
        session.setId(55);
        session.setStudent(student);
        session.setCourse(course);
        session.setStatus("IN_PROGRESS");
        session.setTargetLength(5);
    }

    @Test
    void testGetNextQuestion_EnforcesSubtopicDiversityAndNoRepeats() {
        Question q1 = new Question();
        q1.setId(201);
        q1.setQuestionType(QuestionType.MULTIPLE_CHOICE);
        q1.setQuestionText("Pointer question");
        q1.setRequiresManualGrading(false);
        q1.setSubtopics(List.of(new QuestionSubtopic(q1, s1, BigDecimal.ONE, "MANUAL")));

        Question q2 = new Question();
        q2.setId(202);
        q2.setQuestionType(QuestionType.MULTIPLE_CHOICE);
        q2.setQuestionText("Recursion question");
        q2.setRequiresManualGrading(false);
        q2.setSubtopics(List.of(new QuestionSubtopic(q2, s2, BigDecimal.ONE, "MANUAL")));

        AdaptiveServedQuestion prev = new AdaptiveServedQuestion();
        prev.setQuestion(q1);
        prev.setOrderIndex(1);

        when(sessionRepository.findByIdAndStudentId(55, 1)).thenReturn(Optional.of(session));
        when(servedRepository.findBySessionIdOrderByOrderIndex(55)).thenReturn(List.of(prev));
        when(questionRepository.findAdaptiveEligibleQuestionsByCourseId(10)).thenReturn(List.of(q1, q2));
        when(masteryService.getStudentMasteryForCourse(1, 10)).thenReturn(List.of());
        when(questionStatsRepository.findById(any())).thenReturn(Optional.empty());
        when(servedRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(sessionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AdaptiveNextQuestionResponse next = adaptiveQuizService.getNextQuestion(student, 55);

        assertEquals(202, next.getQuestionId());
        assertEquals(2, next.getOrderIndex());
        assertEquals(List.of("Recursion"), next.getSubtopicNames());
        assertEquals("EXPLORATION", next.getSourceTag());
        assertNotNull(next.getPredictedCorrectProbability());
        assertEquals("MULTIPLE_CHOICE", next.getQuestionType());
        assertEquals("Recursion question", next.getQuestionText());
        verify(servedRepository).save(argThat(sq ->
                sq.getOrderIndex() == 2 && sq.getScoreBreakdown().contains("finalScore") && "EXPLORATION".equals(sq.getSourceTag())));
        verify(sessionRepository).save(argThat(s -> s.getQuestionsServed() == 2));
    }

    @Test
    void testStartSessionSubmitAnswerAndCompleteSession_CoversMasteryScoringAndBoundaries() {
        when(courseRepository.findById(999)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> adaptiveQuizService.startSession(student, 999, 5));

        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(1, 10)).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> adaptiveQuizService.startSession(student, 10, 5));

        when(enrollmentRepository.existsByStudentIdAndCourseId(1, 10)).thenReturn(true);
        when(quizRepository.findByCourseIdAndStatusOrderByCreatedAtDesc(10, QuizStatus.PUBLISHED)).thenReturn(List.of());
        when(quizRepository.save(any())).thenAnswer(inv -> {
            Quiz q = inv.getArgument(0);
            q.setId(70);
            return q;
        });
        when(quizAttemptRepository.countByQuizIdAndStudentId(70, 1)).thenReturn(2L);
        when(quizAttemptRepository.save(any())).thenAnswer(inv -> {
            QuizAttempt qa = inv.getArgument(0);
            qa.setId(80);
            return qa;
        });
        when(sessionRepository.save(any())).thenAnswer(inv -> {
            AdaptiveQuizSession s = inv.getArgument(0);
            if (s.getId() == null) s.setId(90);
            return s;
        });

        AdaptiveSessionResponse started = adaptiveQuizService.startSession(student, 10, 0);
        assertEquals(90, started.getSessionId());
        assertEquals(80, started.getAttemptId());
        assertEquals(10, started.getCourseId());
        assertEquals(10, started.getTargetLength()); // < 1 falls back to 10
        assertEquals(0, started.getQuestionsServed());
        assertEquals("IN_PROGRESS", started.getStatus());
        verify(masteryService).seedColdStartMastery(student, course);

        // Next question with mastery DUE_REVIEW vs WEAK_TAGS + QuestionStats
        StudentSubtopicMastery lowRecallMastery = new StudentSubtopicMastery();
        lowRecallMastery.setSubtopic(s1);
        lowRecallMastery.setTheta(new BigDecimal("-0.50"));
        lowRecallMastery.setAttempts(3);
        lowRecallMastery.setCorrectCount(1);
        lowRecallMastery.setHalfLifeDays(new BigDecimal("2.0"));

        Question dueQ = new Question();
        dueQ.setId(301);
        dueQ.setQuestionType(QuestionType.MULTIPLE_CHOICE);
        dueQ.setQuestionText("Hard pointers");
        dueQ.setSubtopics(List.of(new QuestionSubtopic(dueQ, s1, BigDecimal.ONE, "MANUAL")));
        QuestionStats stats = new QuestionStats();
        stats.setQuestionId(301);
        stats.setEloDifficulty(new BigDecimal("0.40"));

        session.setQuestionsServed(4);
        when(sessionRepository.findByIdAndStudentId(55, 1)).thenReturn(Optional.of(session));
        when(servedRepository.findBySessionIdOrderByOrderIndex(55)).thenReturn(List.of());
        when(questionRepository.findAdaptiveEligibleQuestionsByCourseId(10)).thenReturn(List.of(dueQ));
        when(masteryService.getStudentMasteryForCourse(1, 10)).thenReturn(List.of(lowRecallMastery));
        when(masteryService.computeRecallProbability(eq(lowRecallMastery), any(LocalDateTime.class))).thenReturn(0.45);
        when(questionStatsRepository.findById(301)).thenReturn(Optional.of(stats));
        when(servedRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AdaptiveNextQuestionResponse dueResp = adaptiveQuizService.getNextQuestion(student, 55);
        assertEquals("DUE_REVIEW", dueResp.getSourceTag());

        // submitAnswer -> reaches targetLength (5 >= 5) -> completes session
        QuizAttempt attempt = new QuizAttempt();
        attempt.setId(80);
        session.setAttempt(attempt);
        session.setQuestionsServed(5);
        AdaptiveAnswerRequest ansReq = new AdaptiveAnswerRequest();
        ansReq.setQuestionId(301);
        ansReq.setSubmittedAnswer("A");
        ansReq.setResponseSeconds(12);

        when(questionRepository.findById(301)).thenReturn(Optional.of(dueQ));
        when(autoGradingService.evaluateQuestion(dueQ, "A")).thenReturn(
                new QuestionEvaluationResult(301, QuestionType.MULTIPLE_CHOICE, EvaluationStatus.CORRECT,
                        new BigDecimal("2.00"), new BigDecimal("2.00"), "A", "A", null, "Nice", false)
        );

        AdaptiveAnswerResponse ansResp = adaptiveQuizService.submitAnswer(student, 55, ansReq);
        assertTrue(ansResp.isSessionCompleted());
        assertEquals("CORRECT", ansResp.getEvaluationStatus());
        assertEquals(new BigDecimal("2.00"), ansResp.getAwardedMarks());
        verify(masteryService).recordOutcome(eq(student), eq(dueQ), eq(new BigDecimal("1.0000")), eq(12));
        verify(quizAttemptAnswerRepository).save(any(QuizAttemptAnswer.class));

        // completeSession & non-IN_PROGRESS guard on getNextQuestion
        AdaptiveSessionReportResponse report = adaptiveQuizService.completeSession(student, 55);
        assertEquals("COMPLETED", report.getStatus());
        assertEquals(55, report.getSessionId());
        assertEquals(1, report.getMasteryMap().size());
        assertEquals("pointers", report.getMasteryMap().get(0).getSlug());
        assertEquals(0.45, report.getMasteryMap().get(0).getRecallProbability());

        assertThrows(IllegalStateException.class, () -> adaptiveQuizService.getNextQuestion(student, 55));
    }
}
