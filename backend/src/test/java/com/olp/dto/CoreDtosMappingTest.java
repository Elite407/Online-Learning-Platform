package com.olp.dto;

import com.olp.entity.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CoreDtosMappingTest {

    @Test
    void staticFactoriesAndDtoHelpers_mapNullAndPopulatedEntitiesAccurately() {
        assertNull(CourseDiscussionResponse.fromEntity(null, 0));
        assertNull(CourseCompletionCriteriaResponse.fromEntity(null, 0));
        assertNull(NotificationResponse.fromEntity(null));

        User author = new User("Ada", "ada@olp.test", "h", "instructor");
        author.setId(5);
        Course course = new Course(author, "Systems", "Desc", CourseStatus.PUBLISHED);
        course.setId(10);
        Lecture lec = new Lecture(course, "Intro", "https://youtu.be/dQw4w9WgXcQ", 1);
        lec.setId(15);

        CourseDiscussion disc = new CourseDiscussion(course, author, "Title", "Body", "QUESTIONS", lec);
        disc.setId(20);
        disc.setIsAnswered(true);
        disc.setUpvotes(7);
        CourseDiscussionResponse discDto = CourseDiscussionResponse.fromEntity(disc, 3);
        assertEquals(20, discDto.getId());
        assertEquals(10, discDto.getCourseId());
        assertEquals("Systems", discDto.getCourseTitle());
        assertEquals(5, discDto.getStudentId());
        assertEquals(15, discDto.getLectureId());
        assertEquals(3, discDto.getReplyCount());
        assertTrue(discDto.getIsAnswered());

        CourseCompletionCriteria criteria = new CourseCompletionCriteria(course);
        criteria.setId(30);
        criteria.setMinLessonCompletionPercentage(new BigDecimal("80.0"));
        criteria.setMandatoryLessonIdList(List.of(15));
        criteria.setMandatoryQuizIdList(List.of(25));
        CourseCompletionCriteriaResponse critDto = CourseCompletionCriteriaResponse.fromEntity(criteria, 2L);
        assertTrue(critDto.isLocked());
        assertEquals(2L, critDto.getCertificatesIssuedCount());
        assertEquals(List.of(15), critDto.getMandatoryLessonIds());
        assertEquals(List.of(25), critDto.getMandatoryQuizIds());

        LocalDateTime ts = LocalDateTime.of(2026, 11, 25, 12, 0);
        Notification notif = new Notification(author, "SYSTEM", "Title", "Message", "/link");
        notif.setId(40);
        notif.setCreatedAt(ts);
        NotificationResponse notifDto = NotificationResponse.fromEntity(notif);
        assertEquals(40, notifDto.getId());
        assertEquals(5, notifDto.getUserId());
        assertEquals("/link", notifDto.getLink());

        QuestionEvaluationResult qEval = new QuestionEvaluationResult(
                1, QuestionType.NUMERICAL, EvaluationStatus.CORRECT,
                null, null, "42", "42", new BigDecimal("0.1"), "Great", false);
        assertEquals(BigDecimal.ZERO, qEval.getAwardedMarks());
        qEval.redactCorrectAnswer();
        qEval.redactFeedback();
        assertNull(qEval.getCorrectAnswer());
        assertNull(qEval.getFeedback());

        String summaryWithTol = QuizSettingsResponse.computeMarkingRulesSummary(true, true, new BigDecimal("0.50"));
        assertTrue(summaryWithTol.contains("Negative marking is ENABLED"));
        assertTrue(summaryWithTol.contains("Partial marking is ENABLED"));
        assertTrue(summaryWithTol.contains("0.5"));
        String summaryDisabled = QuizSettingsResponse.computeMarkingRulesSummary(false, false, BigDecimal.ZERO);
        assertTrue(summaryDisabled.contains("DISABLED"));
        assertFalse(summaryDisabled.contains("tolerance"));
    }
}
