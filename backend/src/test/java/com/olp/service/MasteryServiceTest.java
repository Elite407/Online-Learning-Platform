package com.olp.service;

import com.olp.entity.*;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MasteryServiceTest {

    @Mock private StudentSubtopicMasteryRepository masteryRepository;
    @Mock private QuestionStatsRepository questionStatsRepository;
    @Mock private SubtopicRepository subtopicRepository;
    @Mock private QuestionSubtopicRepository questionSubtopicRepository;

    @InjectMocks
    private MasteryService masteryService;

    private User student;
    private Course course;
    private Subtopic recursion;
    private Subtopic complexity;

    @BeforeEach
    void setUp() {
        student = new User("Alice", "alice@olp.com", "hash", "student", "active");
        student.setId(1);
        course = new Course();
        course.setId(10);
        recursion = new Subtopic(course, null, "Recursion", "recursion");
        recursion.setId(100);
        complexity = new Subtopic(course, null, "Time Complexity", "time-complexity");
        complexity.setId(101);
    }

    @Test
    void testRecordOutcome_WeightedCreditAssignmentAndHalfLifeUpdate() {
        Question q = new Question();
        q.setId(50);
        q.setDifficulty("MEDIUM");

        StudentSubtopicMastery mRec = new StudentSubtopicMastery(student, recursion);
        mRec.setTheta(BigDecimal.ZERO);
        StudentSubtopicMastery mComp = new StudentSubtopicMastery(student, complexity);
        mComp.setTheta(BigDecimal.ZERO);

        when(questionStatsRepository.findById(50)).thenReturn(Optional.empty());
        when(questionSubtopicRepository.findByQuestionIdWithSubtopic(50)).thenReturn(List.of(
                new QuestionSubtopic(q, recursion, new BigDecimal("0.750"), "MANUAL"),
                new QuestionSubtopic(q, complexity, new BigDecimal("0.250"), "MANUAL")
        ));
        when(masteryRepository.findByStudentIdAndSubtopicId(1, 100)).thenReturn(Optional.of(mRec));
        when(masteryRepository.findByStudentIdAndSubtopicId(1, 101)).thenReturn(Optional.of(mComp));
        when(masteryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(questionStatsRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        masteryService.recordOutcome(student, q, BigDecimal.ONE, 15);

        assertTrue(mRec.getTheta().doubleValue() > mComp.getTheta().doubleValue());
        assertEquals(1, mRec.getAttempts());
        assertEquals(1, mRec.getCorrectCount());
    }

    @Test
    void testComputeRecallProbability_DecaysWithHalfLife() {
        StudentSubtopicMastery m = new StudentSubtopicMastery(student, recursion);
        m.setHalfLifeDays(BigDecimal.valueOf(2.0));
        LocalDateTime now = LocalDateTime.now();
        m.setLastCorrectAt(now.minusDays(2));

        double p = masteryService.computeRecallProbability(m, now);
        assertEquals(0.5, p, 0.02);
    }

    @Test
    void testFiftyQuestionEloSimulation_ConvergesPositiveForStrongStudent() {
        Question q = new Question();
        q.setId(77);
        q.setDifficulty("MEDIUM");

        StudentSubtopicMastery mRec = new StudentSubtopicMastery(student, recursion);
        QuestionStats stats = new QuestionStats(q, BigDecimal.ZERO);

        when(questionStatsRepository.findById(77)).thenReturn(Optional.of(stats));
        when(questionSubtopicRepository.findByQuestionIdWithSubtopic(77))
                .thenReturn(List.of(new QuestionSubtopic(q, recursion, BigDecimal.ONE, "MANUAL")));
        when(masteryRepository.findByStudentIdAndSubtopicId(1, 100)).thenReturn(Optional.of(mRec));
        when(masteryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(questionStatsRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        for (int i = 0; i < 50; i++) {
            BigDecimal outcome = (i % 5 == 0) ? BigDecimal.ZERO : BigDecimal.ONE; // 80% accuracy
            masteryService.recordOutcome(student, q, outcome, 10);
        }

        assertTrue(mRec.getTheta().doubleValue() > 0.5, "Strong student theta should converge positively");
        assertEquals(50, stats.getTimesServed());
    }

    @Test
    void testColdStartLookupHalfLifeDoublingAndBoundaries_KillsRemainingMutants() {
        // Null guards & empty lookups
        masteryService.seedColdStartMastery(null, course);
        masteryService.seedColdStartMastery(student, null);
        verify(masteryRepository, never()).save(any());
        assertTrue(masteryService.getStudentMasteryForCourse(null, 10).isEmpty());
        assertTrue(masteryService.getStudentMasteryForCourse(1, null).isEmpty());

        // seedColdStartMastery creates missing subtopics only
        when(subtopicRepository.findByCourseId(10)).thenReturn(List.of(recursion, complexity));
        when(masteryRepository.findByStudentIdAndSubtopicId(1, 100)).thenReturn(Optional.empty());
        when(masteryRepository.findByStudentIdAndSubtopicId(1, 101))
                .thenReturn(Optional.of(new StudentSubtopicMastery(student, complexity)));
        masteryService.seedColdStartMastery(student, course);
        verify(masteryRepository, times(1)).save(argThat(m -> m.getSubtopic().getId().equals(100)));

        when(masteryRepository.findByStudentIdAndCourseId(1, 10))
                .thenReturn(List.of(new StudentSubtopicMastery(student, recursion)));
        assertEquals(1, masteryService.getStudentMasteryForCourse(1, 10).size());

        // computeRecallProbability boundaries: null mastery/lastCorrectAt -> 0.5; halfLife <= 0 falls back to 1.0
        assertEquals(0.5, masteryService.computeRecallProbability(null, LocalDateTime.now()));
        StudentSubtopicMastery zeroHl = new StudentSubtopicMastery(student, recursion);
        zeroHl.setHalfLifeDays(BigDecimal.ZERO);
        LocalDateTime now = LocalDateTime.now();
        zeroHl.setLastCorrectAt(now.minusDays(1));
        assertEquals(0.5, masteryService.computeRecallProbability(zeroHl, now), 0.01);

        // sigmoid & difficultyPrior exact checks
        assertEquals(0.5, MasteryService.sigmoid(0.0), 1e-9);
        assertEquals(-0.5, MasteryService.difficultyPrior("EASY"));
        assertEquals(0.5, MasteryService.difficultyPrior("HARD"));
        assertEquals(0.0, MasteryService.difficultyPrior(null));

        // recordOutcome: null guard, question.getSubtopics fallback, >=12h half-life doubling, and responseSeconds avg
        masteryService.recordOutcome(null, new Question(), BigDecimal.ONE, 5);
        Question q = new Question();
        q.setId(88);
        q.setDifficulty("HARD");
        q.setSubtopics(List.of(new QuestionSubtopic(q, recursion, BigDecimal.ONE, "MANUAL")));

        StudentSubtopicMastery m = new StudentSubtopicMastery(student, recursion);
        m.setTheta(BigDecimal.ZERO);
        m.setAttempts(0);
        m.setHalfLifeDays(new BigDecimal("4.0"));
        m.setLastCorrectAt(now.minusHours(12));
        QuestionStats stats = new QuestionStats(q, new BigDecimal("0.50"));
        stats.setTimesServed(1);
        stats.setTimesCorrect(0);
        stats.setAvgSeconds(new BigDecimal("10.00"));

        when(questionStatsRepository.findById(88)).thenReturn(Optional.of(stats));
        when(questionSubtopicRepository.findByQuestionIdWithSubtopic(88)).thenReturn(List.of());
        when(masteryRepository.findByStudentIdAndSubtopicId(1, 100)).thenReturn(Optional.of(m));
        when(masteryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(questionStatsRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        masteryService.recordOutcome(student, q, new BigDecimal("0.999"), 0);
        assertEquals(new BigDecimal("8.000"), m.getHalfLifeDays());
        assertEquals(1, m.getAttempts());
        assertEquals(1, m.getCorrectCount());
        assertEquals(2, stats.getTimesServed());
        assertEquals(1, stats.getTimesCorrect());
        assertEquals(new BigDecimal("5.00"), stats.getAvgSeconds());
        assertTrue(stats.getEloDifficulty().doubleValue() < 0.50);
    }
}
