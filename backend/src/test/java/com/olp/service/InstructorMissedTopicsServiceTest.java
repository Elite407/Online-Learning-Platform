package com.olp.service;

import com.olp.dto.MissedQuestionMetricDto;
import com.olp.dto.MissedTopicsAiFeedDto;
import com.olp.dto.MissedTopicsAnalyticsResponse;
import com.olp.entity.Course;
import com.olp.entity.EvaluationStatus;
import com.olp.entity.ExamAttemptAnswer;
import com.olp.entity.Question;
import com.olp.entity.QuestionType;
import com.olp.entity.QuizAttemptAnswer;
import com.olp.entity.ReportedQuestion;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.ExamAttemptAnswerRepository;
import com.olp.repository.QuizAttemptAnswerRepository;
import com.olp.repository.ReportedQuestionRepository;
import com.olp.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InstructorMissedTopicsServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseInstructorRepository courseInstructorRepository;
    @Mock private QuizAttemptAnswerRepository quizAttemptAnswerRepository;
    @Mock private ExamAttemptAnswerRepository examAttemptAnswerRepository;
    @Mock private ReportedQuestionRepository reportedQuestionRepository;
    @Mock private UserRepository userRepository;

    private InstructorMissedTopicsService service;
    private User instructor;
    private User pendingInstructor;
    private User student;
    private User outsider;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new InstructorMissedTopicsService(
                courseRepository, courseInstructorRepository, quizAttemptAnswerRepository,
                examAttemptAnswerRepository, reportedQuestionRepository, userRepository
        );
        instructor = new User("Ada", "ada@olp.test", "hash", "instructor", "active");
        instructor.setId(1);
        pendingInstructor = new User("Pending", "p@olp.test", "hash", "instructor", "pending");
        pendingInstructor.setId(2);
        student = new User("Student", "s@olp.test", "hash", "student", "active");
        student.setId(3);
        outsider = new User("Outsider", "o@olp.test", "hash", "instructor", "active");
        outsider.setId(4);
        course = new Course(instructor, "Data Structures", "Desc", (com.olp.entity.CourseStatus) null);
        course.setId(50);
    }

    private Question question(Integer id, String text, String topic, String tags, String defaultMarks) {
        Question q = new Question();
        q.setId(id);
        q.setQuestionText(text);
        q.setQuestionType(QuestionType.MULTIPLE_CHOICE);
        q.setTopic(topic);
        q.setTags(tags);
        q.setDifficulty("MEDIUM");
        q.setDefaultMarks(new BigDecimal(defaultMarks));
        return q;
    }

    private QuizAttemptAnswer quizAns(Question q, EvaluationStatus status, String awarded, String max, String text) {
        return new QuizAttemptAnswer(null, q, text,
                awarded != null ? new BigDecimal(awarded) : null,
                max != null ? new BigDecimal(max) : null,
                status, null, LocalDateTime.now());
    }

    private ExamAttemptAnswer examAns(Question q, String marks, String text) {
        ExamAttemptAnswer a = new ExamAttemptAnswer(null, q, text, LocalDateTime.now());
        a.setMarksAwarded(marks != null ? new BigDecimal(marks) : null);
        return a;
    }

    @Test
    void resolveUserAndValidation_enforceAuthActiveRoleDeletedCourseAndFilterArgs() {
        assertThrows(InvalidCredentialsException.class, () -> service.resolveUser(null));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken(instructor, null)));
        when(userRepository.findByEmail("ada@olp.test")).thenReturn(Optional.of(instructor));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken("ada@olp.test", null)));

        assertThrows(InvalidCredentialsException.class,
                () -> service.getMissedTopicsAnalytics(null, 50, 10, "ALL", null, null, null, false, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.getMissedTopicsAnalytics(instructor, null, 10, "ALL", null, null, null, false, null, null));
        assertThrows(AccessDeniedException.class,
                () -> service.getMissedTopicsAnalytics(student, 50, 10, "ALL", null, null, null, false, null, null));
        assertThrows(AccessDeniedException.class,
                () -> service.getMissedTopicsAnalytics(pendingInstructor, 50, 10, "ALL", null, null, null, false, null, null));

        Course deleted = new Course(instructor, "Old", "Desc", (com.olp.entity.CourseStatus) null);
        deleted.setId(51);
        deleted.setDeleted(true);
        when(courseRepository.findById(51)).thenReturn(Optional.of(deleted));
        assertThrows(ResourceNotFoundException.class,
                () -> service.getMissedTopicsAnalytics(instructor, 51, 10, "ALL", null, null, null, false, null, null));

        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(50, 4)).thenReturn(false);
        assertThrows(AccessDeniedException.class,
                () -> service.getMissedTopicsAnalytics(outsider, 50, 10, "ALL", null, null, null, false, null, null));

        assertThrows(IllegalArgumentException.class,
                () -> service.getMissedTopicsAnalytics(instructor, 50, 10, "ASSIGNMENT", null, null, null, false, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.getMissedTopicsAnalytics(instructor, 50, 10, "ALL", null, null, null, false, 120.0, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.getMissedTopicsAnalytics(instructor, 50, 10, "ALL", null, "2026-11-20", "2026-11-01", false, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.getMissedTopicsAnalytics(instructor, 50, 10, "ALL", null, "bad", null, false, null, null));
    }

    @Test
    void analyticsQuestionsAndAiFeed_rankTopicsFlagAmbiguousAndCorrelateReports() {
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));

        Question qHard = question(101, "Red-Black Tree rotations?", "Balanced Trees", "trees, bst ; hard", "4.00");
        Question qEasy = question(102, "Array index lookup O(?)?", "Arrays", "basics", "2.00");
        Question qNoTopic = question(103, "Ambiguous question?", "  ", "", "2.00");

        // qHard: 1 correct, 1 partial, 2 incorrect across quiz + exam => 25% accuracy <= 30% threshold + reported
        when(quizAttemptAnswerRepository.findSubmittedAnswersForAnalytics(eq(50), any(), eq(false), any(), any()))
                .thenReturn(List.of(
                        quizAns(qHard, EvaluationStatus.CORRECT, "4.0", "4.0", "A"),
                        quizAns(qHard, EvaluationStatus.PARTIALLY_CORRECT, "2.0", "4.0", "B"),
                        quizAns(qHard, EvaluationStatus.MANUAL_GRADING_REQUIRED, null, "4.0", "pending"),
                        quizAns(qEasy, EvaluationStatus.CORRECT, "2.0", "2.0", "O(1)"),
                        quizAns(qNoTopic, EvaluationStatus.INCORRECT, "0.0", "2.0", "wrong"),
                        quizAns(qNoTopic, EvaluationStatus.UNANSWERED, "0.0", "2.0", " ")
                ));

        when(examAttemptAnswerRepository.findSubmittedAnswersForAnalytics(eq(50), any(), eq(false), any(), any()))
                .thenReturn(List.of(
                        examAns(qHard, "0.0", "wrong"),
                        examAns(qHard, "0.0", ""),
                        examAns(qEasy, "2.0", "O(1)"),
                        examAns(qHard, null, "ungraded subjective"),
                        examAns(qEasy, null, " ")
                ));

        ReportedQuestion rq = new ReportedQuestion();
        rq.setQuestionId(101);
        rq.setReportCount(2);
        when(reportedQuestionRepository.findByCourseId(50)).thenReturn(List.of(rq));

        MissedTopicsAnalyticsResponse resp = service.getMissedTopicsAnalytics(
                instructor, 50, 200, "ALL", null, "2026-11-01", "2026-11-30", false, 30.0, 3);

        assertEquals(100, resp.getTopN()); // clamped at MAX_TOP_N
        assertEquals(3, resp.getTotalQuestionsAnalyzed());
        assertEquals(3, resp.getTotalTopicsAnalyzed()); // Balanced Trees, Arrays, Uncategorized
        assertEquals(9L, resp.getTotalEvaluatedResponses());
        assertEquals(1, resp.getAmbiguousQuestionsCount());

        MissedQuestionMetricDto ambiguous = resp.getPossiblyAmbiguousQuestions().get(0);
        assertEquals(101, ambiguous.getQuestionId());
        assertEquals("MIXED", ambiguous.getAssessmentScope());
        assertEquals(4L, ambiguous.getTotalAttempts());
        assertEquals(1L, ambiguous.getCorrectCount());
        assertEquals(2L, ambiguous.getPendingGradingCount());
        assertEquals(2, ambiguous.getReportedCount());
        assertEquals(2, ambiguous.getAmbiguityReasons().size());
        assertEquals("/api/instructor/questions/101", ambiguous.getQuestionLink());

        // First topic has 100% wrong rate (Uncategorized), then Balanced Trees (75% wrong = CRITICAL), Arrays (33.3% = LOW)
        assertEquals("CRITICAL", resp.getTopMissedTopics().get(0).getSeverity());
        assertFalse(resp.getTopMissedTags().isEmpty());
        assertTrue(resp.getAiSummaryFeed().getSummaryNarrative().contains("flagged as possibly ambiguous"));

        // ambiguousOnly filter + AI feed entry point
        List<MissedQuestionMetricDto> onlyAmbiguous = service.getMissedQuestions(
                instructor, 50, 10, "ALL", null, null, null, false, true, 30.0, 3);
        assertEquals(1, onlyAmbiguous.size());
        assertEquals(101, onlyAmbiguous.get(0).getQuestionId());

        List<MissedQuestionMetricDto> topAll = service.getMissedQuestions(
                instructor, 50, 10, "ALL", null, null, null, false, false, 30.0, 3);
        assertEquals(3, topAll.size());

        MissedTopicsAiFeedDto feed = service.getMissedTopicsAiFeed(instructor, 50, null, "ALL", null, null, null, false);
        assertEquals(9L, feed.getTotalEvaluatedResponses());

        // Empty dataset narrative
        when(quizAttemptAnswerRepository.findSubmittedAnswersForAnalytics(eq(50), any(), eq(true), any(), any()))
                .thenReturn(List.of());
        MissedTopicsAnalyticsResponse empty = service.getMissedTopicsAnalytics(
                instructor, 50, null, "QUIZ", 1, null, null, true, null, null);
        assertTrue(empty.getAiSummaryFeed().getSummaryNarrative().contains("No evaluated quiz or exam responses"));
    }

    @Test
    void severityBoundariesDerivedStatusesExamOnlyScopeAdminAccessAndSingularPluralNarratives() {
        when(userRepository.findByEmail("missing@olp.test")).thenReturn(Optional.empty());
        assertThrows(InvalidCredentialsException.class,
                () -> service.resolveUser(new UsernamePasswordAuthenticationToken("missing@olp.test", null)));

        // Admin with non-active status bypasses ownership; co-instructor also allowed
        User adminPending = new User("Admin", "adm@olp.test", "hash", "admin", "suspended");
        adminPending.setId(99);
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(examAttemptAnswerRepository.findSubmittedAnswersForAnalytics(eq(50), eq(12), eq(false), any(), any()))
                .thenReturn(List.of());

        MissedTopicsAnalyticsResponse examOnly = service.getMissedTopicsAnalytics(
                adminPending, 50, 0, " exam ", 12, "2026-11-01T08:00:00", "2026-11-30T18:00:00", false, 0.0, 1);
        assertEquals("EXAM", examOnly.getAssessmentType());
        assertEquals(1, examOnly.getTopN()); // clamped min 1
        assertEquals(0.0, examOnly.getAmbiguousAccuracyThreshold());
        assertEquals(0.0, examOnly.getOverallAccuracyPercentage());
        assertEquals(0.0, examOnly.getOverallWrongRatePercentage());
        assertThrows(IllegalArgumentException.class,
                () -> service.getMissedTopicsAnalytics(instructor, 50, 1, "ALL", null, null, null, false, -0.5, null));

        // Co-instructor authorized
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(50, 4)).thenReturn(true);

        // Build 4 topics hitting exact severity boundaries + derived quiz status + exam partial credit + 2 flagged questions
        Question qCrit = question(201, "Q Crit", "CritTopic", "t1", "4.00"); // 60% wrong (3/5 wrong)
        Question qHigh = question(202, "Q High", "HighTopic", "t2", "4.00"); // 40% wrong (2/5 wrong) -> 1 report & <=50% wrong
        Question qMod = question(203, "Q Mod", "ModTopic", "t3", "4.00");   // 25% wrong (1/4 wrong)
        Question qLow = question(204, "Q Low", "LowTopic", "t4", "4.00");   // 0% wrong (0/2 wrong)

        when(quizAttemptAnswerRepository.findSubmittedAnswersForAnalytics(eq(50), org.mockito.ArgumentMatchers.isNull(), eq(false), any(), any()))
                .thenReturn(List.of(
                        // qCrit: 2 correct, 3 wrong (via PUBLISHED derived status branches) => 60% wrong = CRITICAL, 40% acc
                        quizAns(qCrit, EvaluationStatus.PUBLISHED, "4.0", "4.0", "ok"),
                        quizAns(qCrit, EvaluationStatus.EVALUATED_UNPUBLISHED, "4.0", "4.0", "ok"),
                        quizAns(qCrit, EvaluationStatus.PUBLISHED, "2.0", "4.0", "part"),
                        quizAns(qCrit, EvaluationStatus.PUBLISHED, "0.0", "4.0", " "),
                        quizAns(qCrit, EvaluationStatus.PUBLISHED, "0.0", "4.0", "bad"),
                        // qHigh: 3 correct, 2 wrong => 40% wrong = HIGH, 60% acc -> with reportCount=1 (not <=50%) vs qCrit reported
                        quizAns(qHigh, EvaluationStatus.CORRECT, "4.0", "4.0", "a"),
                        quizAns(qHigh, EvaluationStatus.CORRECT, "4.0", "4.0", "a"),
                        quizAns(qHigh, EvaluationStatus.CORRECT, "4.0", "4.0", "a"),
                        quizAns(qHigh, EvaluationStatus.INCORRECT, "0.0", "4.0", "b"),
                        // qMod: 3 correct, 1 wrong => 25% wrong = MODERATE
                        quizAns(qMod, EvaluationStatus.CORRECT, "4.0", "4.0", "a"),
                        quizAns(qMod, EvaluationStatus.CORRECT, "4.0", "4.0", "a"),
                        quizAns(qMod, EvaluationStatus.CORRECT, "4.0", "4.0", "a"),
                        quizAns(qMod, EvaluationStatus.INCORRECT, "0.0", "4.0", "b"),
                        // qLow: 2 correct => 0% wrong = LOW
                        quizAns(qLow, EvaluationStatus.CORRECT, "4.0", "4.0", "a"),
                        quizAns(qLow, EvaluationStatus.CORRECT, "4.0", "4.0", "a")
                ));
        when(examAttemptAnswerRepository.findSubmittedAnswersForAnalytics(eq(50), org.mockito.ArgumentMatchers.isNull(), eq(false), any(), any()))
                .thenReturn(List.of(
                        examAns(qHigh, "1.5", "partial") // counts as partial on exam
                ));
        ReportedQuestion rNull = new ReportedQuestion();
        rNull.setQuestionId(201);
        rNull.setReportCount(null); // defaults to 1 ("1 student with 40.0%")
        when(reportedQuestionRepository.findByCourseId(50)).thenReturn(List.of(rNull));

        MissedTopicsAnalyticsResponse res = service.getMissedTopicsAnalytics(
                outsider, 50, 10, "ALL", null, null, null, false, 45.0, 5);
        assertEquals(4, res.getTopMissedTopics().size());
        assertEquals("CRITICAL", res.getTopMissedTopics().get(0).getSeverity());
        assertEquals("HIGH", res.getTopMissedTopics().get(1).getSeverity());
        assertEquals("MODERATE", res.getTopMissedTopics().get(2).getSeverity());
        assertEquals("LOW", res.getTopMissedTopics().get(3).getSeverity());
        assertTrue(res.getTopMissedTopics().get(0).getTopicQuestionBankLink().contains("CritTopic"));
        assertTrue(res.getAiSummaryFeed().getPriorityReviewTopics().containsAll(List.of("CritTopic", "HighTopic")));
        assertFalse(res.getAiSummaryFeed().getPriorityReviewTopics().contains("ModTopic"));
        assertTrue(res.getAiSummaryFeed().getSummaryNarrative().contains("1 question is flagged"));
        assertTrue(res.getPossiblyAmbiguousQuestions().get(0).getAmbiguityReasons().get(1).contains("1 student with 40.0%"));
    }
}
