package com.olp.entity;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CoreEntitiesDomainTest {

    @Test
    void enumsAndConverters_parseNormalizeAndRejectInvalidValues() {
        assertEquals(CourseStatus.PENDING_REVIEW, CourseStatus.fromString(" pending-review "));
        assertEquals(CourseStatus.CHANGES_REQUESTED, CourseStatus.fromString("changes requested"));
        assertEquals("PUBLISHED", CourseStatus.PUBLISHED.toValue());
        assertThrows(IllegalArgumentException.class, () -> CourseStatus.fromString("  "));
        assertThrows(IllegalArgumentException.class, () -> CourseStatus.fromString("NONEXISTENT"));

        CourseStatusConverter statusConv = new CourseStatusConverter();
        assertNull(statusConv.convertToDatabaseColumn(null));
        assertEquals("pending_review", statusConv.convertToDatabaseColumn(CourseStatus.PENDING_REVIEW));
        assertNull(statusConv.convertToEntityAttribute(null));
        assertEquals(CourseStatus.PUBLISHED, statusConv.convertToEntityAttribute("published"));

        assertEquals(CourseInstructorRole.OWNER, CourseInstructorRole.fromString("owner"));
        assertEquals(CourseInstructorRole.CO_INSTRUCTOR, CourseInstructorRole.fromString("co-instructor"));
        assertEquals("co-instructor", CourseInstructorRole.CO_INSTRUCTOR.toDatabaseValue());
        assertEquals("owner", CourseInstructorRole.OWNER.toDatabaseValue());
        assertThrows(IllegalArgumentException.class, () -> CourseInstructorRole.fromString(null));
        assertThrows(IllegalArgumentException.class, () -> CourseInstructorRole.fromString("guest"));

        CourseInstructorRoleConverter roleConv = new CourseInstructorRoleConverter();
        assertNull(roleConv.convertToDatabaseColumn(null));
        assertEquals("co-instructor", roleConv.convertToDatabaseColumn(CourseInstructorRole.CO_INSTRUCTOR));
        assertNull(roleConv.convertToEntityAttribute(null));
        assertEquals(CourseInstructorRole.OWNER, roleConv.convertToEntityAttribute("owner"));

        assertEquals(LessonType.VIDEO, LessonType.fromString("video"));
        assertEquals(LessonType.ASSIGNMENT, LessonType.fromString(" assignment "));
        assertThrows(IllegalArgumentException.class, () -> LessonType.fromString(""));
        assertThrows(IllegalArgumentException.class, () -> LessonType.fromString("GAME"));

        assertNull(DiscountType.fromString("  "));
        assertEquals(DiscountType.PERCENTAGE, DiscountType.fromString("percent"));
        assertEquals(DiscountType.FIXED, DiscountType.fromString("amount"));
        assertEquals(DiscountType.FIXED, DiscountType.fromString("fixed_amount"));
        assertThrows(IllegalArgumentException.class, () -> DiscountType.fromString("BOGO"));

        assertEquals(QuestionCorrectionPolicy.AWARD_FULL_MARKS, QuestionCorrectionPolicy.fromString(" "));
        assertEquals(QuestionCorrectionPolicy.DROP_AND_RESCALE, QuestionCorrectionPolicy.fromString("drop_and_rescale"));
        assertThrows(IllegalArgumentException.class, () -> QuestionCorrectionPolicy.fromString("NOPE"));
    }

    @Test
    void courseExamExamAttemptAndQuizDomainHelpers_enforceBoundariesAndLifecycleDefaults() {
        User inst = new User("Ada", "ada@olp.test", "h", "instructor");
        Course course = new Course(inst, "Sys", "Desc", "pending_review", "needs syllabus");
        assertEquals(CourseStatus.PENDING_REVIEW, course.getStatus());
        assertEquals("needs syllabus", course.getRejectionReason());
        assertTrue(course.isFree());
        course.setPrice(null);
        assertTrue(course.isFree());
        course.setPrice(new BigDecimal("499.00"));
        assertFalse(course.isFree());
        course.setCategory("  ");
        assertEquals("General", course.getCategory());
        course.setLearningOutcomesList(List.of("Master locks", "Design Paxos"));
        assertEquals(List.of("Master locks", "Design Paxos"), course.getLearningOutcomesList());
        course.setLearningOutcomes("Line 1\n\nLine 2");
        assertEquals(List.of("Line 1", "Line 2"), course.getLearningOutcomesList());
        course.setLearningOutcomesList(List.of());
        assertNull(course.getLearningOutcomes());
        course.setStatus("unpublished");
        assertEquals(CourseStatus.UNPUBLISHED, course.getStatus());

        LocalDateTime now = LocalDateTime.of(2026, 11, 20, 10, 0);
        Exam exam = new Exam(course, inst, "Midterm", null, null,
                now.minusHours(1), now.plusHours(1), 120, null, null, null, null, null, null, null, null);
        exam.onCreate();
        assertEquals("UTC", exam.getTimeZone());
        assertEquals(new BigDecimal("100.00"), exam.getMaxMarks());
        assertTrue(exam.isInsideWindow(now.minusHours(1))); // inclusive start
        assertTrue(exam.isInsideWindow(now.plusHours(1)));  // inclusive end
        assertFalse(exam.isInsideWindow(now.plusHours(1).plusSeconds(1)));
        assertFalse(exam.isInsideWindow(null));
        // 120 min from now exceeds endWindow (now+1h), so clamped to endWindow
        assertEquals(now.plusHours(1), exam.computeExpiresAt(now));

        ExamAttempt attempt = new ExamAttempt(exam, inst, null, now, now.plusMinutes(30));
        attempt.onCreate();
        assertEquals(1, attempt.getAttemptNumber());
        assertEquals("IN_PROGRESS", attempt.getStatus());
        assertFalse(attempt.isExpired(now.plusMinutes(30))); // not after
        assertTrue(attempt.isExpired(now.plusMinutes(30).plusSeconds(1)));
        attempt.setStatus("SUBMITTED");
        assertFalse(attempt.isExpired(now.plusHours(2))); // submitted never expired

        Quiz quiz = new Quiz();
        quiz.setShowCorrectAnswers(true);
        quiz.setShowFeedback(true);
        quiz.setFeedbackReleased(true);
        quiz.setAnswerReleaseTiming("AFTER_DEADLINE");
        assertFalse(quiz.isCorrectAnswersVisible(now)); // null deadline
        quiz.setAvailableUntil(now);
        assertTrue(quiz.isCorrectAnswersVisible(now)); // boundary !isBefore
        assertFalse(quiz.isCorrectAnswersVisible(now.minusSeconds(1)));
        quiz.setAnswerReleaseTiming("NEVER");
        assertFalse(quiz.isFeedbackVisible(now.plusDays(1)));
        quiz.setIsExam(true);
        quiz.setShowCorrectAnswers(null);
        quiz.setShowFeedback(null);
        quiz.setAnswerReleaseTiming(null);
        quiz.onCreate();
        assertFalse(quiz.getShowCorrectAnswers());
        assertEquals("AFTER_DEADLINE", quiz.getAnswerReleaseTiming());
    }
}
