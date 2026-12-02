package com.olp.entity;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class AdaptiveQuizEntitiesTest {

    @Test
    void testDefaultEntityValuesAndLifecycleHooks() {
        Course course = new Course();
        course.setId(1);
        User student = new User();
        student.setId(2);
        Question question = new Question();
        question.setId(10);

        Subtopic subtopic = new Subtopic(course, null, "Recursion", "recursion");
        subtopic.onCreate();
        assertNotNull(subtopic.getCreatedAt());

        QuestionSubtopic qs = new QuestionSubtopic(question, subtopic, null, null);
        qs.onCreate();
        assertEquals(BigDecimal.ONE, qs.getWeight());
        assertEquals("MANUAL", qs.getSource());

        StudentSubtopicMastery mastery = new StudentSubtopicMastery(student, subtopic);
        mastery.onSave();
        assertEquals(BigDecimal.ZERO, mastery.getTheta());
        assertEquals(BigDecimal.ONE, mastery.getHalfLifeDays());
        assertEquals(0, mastery.getAttempts());

        QuestionStats stats = new QuestionStats(question, new BigDecimal("-0.500"));
        stats.onSave();
        assertEquals(10, stats.getQuestionId());
        assertEquals(new BigDecimal("-0.500"), stats.getEloDifficulty());

        AdaptiveQuizSession session = new AdaptiveQuizSession();
        session.onCreate();
        assertEquals(10, session.getTargetLength());
        assertEquals("IN_PROGRESS", session.getStatus());
        assertEquals("v1", session.getStrategyVersion());
    }
}