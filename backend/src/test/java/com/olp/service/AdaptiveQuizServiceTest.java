package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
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
    }
}
