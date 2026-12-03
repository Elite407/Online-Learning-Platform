package com.olp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.olp.dto.AiPerformanceSummaryResponse;
import com.olp.dto.AiPerformanceSummaryReviewRequest;
import com.olp.dto.CourseProgressResponse;
import com.olp.dto.MissedTopicMetricDto;
import com.olp.dto.MissedTopicsAiFeedDto;
import com.olp.entity.Course;
import com.olp.entity.Enrollment;
import com.olp.entity.Quiz;
import com.olp.entity.QuizAttempt;
import com.olp.entity.User;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.EnrollmentRepository;
import com.olp.repository.QuizAttemptRepository;
import com.olp.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InstructorAnalyticsSummaryServiceTest {

    @Mock private InstructorMissedTopicsService missedTopicsService;
    @Mock private InstructorAiProvider aiProvider;
    @Mock private CourseRepository courseRepository;
    @Mock private CourseInstructorRepository courseInstructorRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private CourseProgressService courseProgressService;
    @Mock private UserRepository userRepository;

    private InstructorAnalyticsSummaryService service;
    private User instructor;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new InstructorAnalyticsSummaryService(
                missedTopicsService,
                aiProvider,
                courseRepository,
                courseInstructorRepository,
                enrollmentRepository,
                quizAttemptRepository,
                courseProgressService,
                userRepository
        );

        instructor = new User();
        instructor.setId(20);
        instructor.setName("Prof. Ada");
        instructor.setEmail("ada@olp.edu");
        instructor.setRole("instructor");
        instructor.setAccountStatus("active");

        course = new Course();
        course.setId(202);
        course.setTitle("Distributed Systems");
        course.setInstructor(instructor);
    }

    @Test
    void performanceSummaryStripsAllStudentPiiAndSupportsRefreshAndReviewGate() throws Exception {
        User s1 = new User();
        s1.setId(501);
        s1.setName("Alice SecretName");
        s1.setEmail("alice.secret@student.edu");

        User s2 = new User();
        s2.setId(502);
        s2.setName("Bob Confidential");
        s2.setEmail("bob.private@student.edu");

        Enrollment e1 = new Enrollment();
        e1.setCourse(course);
        e1.setStudent(s1);
        Enrollment e2 = new Enrollment();
        e2.setCourse(course);
        e2.setStudent(s2);

        Quiz quiz = new Quiz();
        quiz.setId(90);
        quiz.setTotalMarks(new BigDecimal("10"));
        quiz.setPassingMarks(new BigDecimal("6"));

        QuizAttempt a1 = new QuizAttempt();
        a1.setQuiz(quiz);
        a1.setStudent(s1);
        a1.setObtainedMarks(new BigDecimal("8"));

        QuizAttempt a2 = new QuizAttempt();
        a2.setQuiz(quiz);
        a2.setStudent(s2);
        a2.setObtainedMarks(new BigDecimal("3"));

        MissedTopicMetricDto weakTopic = new MissedTopicMetricDto();
        weakTopic.setTopic("Raft Consensus");
        weakTopic.setAccuracyPercentage(42.0);
        weakTopic.setWrongRatePercentage(58.0);
        weakTopic.setTotalAttempts(14);
        weakTopic.setSeverity("HIGH");

        MissedTopicsAiFeedDto feed = new MissedTopicsAiFeedDto();
        feed.setCourseId(202);
        feed.setCourseTitle("Distributed Systems");
        feed.setTotalEvaluatedResponses(28);
        feed.setOverallCohortAccuracyPercentage(68.5);
        feed.setOverallCohortWrongRatePercentage(31.5);
        feed.setPriorityReviewTopics(List.of("Raft Consensus"));
        feed.setWeakestTopics(List.of(weakTopic));

        when(courseRepository.findById(202)).thenReturn(Optional.of(course));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(202, 20)).thenReturn(false);
        when(missedTopicsService.getMissedTopicsAiFeed(eq(instructor), eq(202), eq(5), any(), any(), any(), any(), any()))
                .thenReturn(feed);
        when(enrollmentRepository.findByCourseId(202)).thenReturn(List.of(e1, e2));
        when(courseProgressService.getCourseProgress(501, 202)).thenReturn(new CourseProgressResponse(202, 10, 10, 100.0, List.of()));
        when(courseProgressService.getCourseProgress(502, 202)).thenReturn(new CourseProgressResponse(202, 2, 10, 20.0, List.of()));
        when(quizAttemptRepository.findAttemptsForPerformanceExport(eq(202), isNull(), eq(false), isNull(), isNull()))
                .thenReturn(List.of(a1, a2));

        when(aiProvider.summarizePerformanceTrends(any())).thenReturn(
                new InstructorAiProvider.PerformanceSummaryResult(
                        List.of("Half the cohort completed all lectures."),
                        List.of("Raft Consensus (58.0% wrong rate)"),
                        "1 of 2 enrolled learners show at-risk indicators.",
                        List.of("Run a live walkthrough of leader election."),
                        "AI-generated",
                        "GEMINI_ANALYTICS",
                        false,
                        null
                )
        );

        AiPerformanceSummaryResponse first = service.getPerformanceTrendSummary(instructor, 202, false, "ALL", false);

        assertEquals("AI-generated", first.getLabel());
        assertEquals("DRAFT", first.getReviewStatus());
        assertFalse(first.isCached());
        assertEquals(2, first.getAnonymizedMetrics().get("totalEnrolledStudents"));
        assertEquals(1, first.getAnonymizedMetrics().get("atRiskStudentCount"));
        assertEquals(50.0, first.getAnonymizedMetrics().get("cohortPassRatePercentage"));

        // CRITICAL PRIVACY ASSERTION: verify ZERO student PII was transmitted to InstructorAiProvider
        ArgumentCaptor<InstructorAiProvider.PerformanceSummaryCommand> cmdCaptor =
                ArgumentCaptor.forClass(InstructorAiProvider.PerformanceSummaryCommand.class);
        verify(aiProvider, times(1)).summarizePerformanceTrends(cmdCaptor.capture());
        String serializedPayload = new ObjectMapper().writeValueAsString(cmdCaptor.getValue().anonymizedMetrics());
        assertFalse(serializedPayload.contains("Alice"));
        assertFalse(serializedPayload.contains("Bob"));
        assertFalse(serializedPayload.contains("@student.edu"));
        assertFalse(serializedPayload.contains("501"));
        assertFalse(serializedPayload.contains("502"));
        assertFalse(serializedPayload.toLowerCase().contains("studentname"));
        assertFalse(serializedPayload.toLowerCase().contains("studentemail"));
        assertFalse(serializedPayload.toLowerCase().contains("studentid"));

        // Default call returns cached summary without invoking AI provider again
        AiPerformanceSummaryResponse cached = service.getPerformanceTrendSummary(instructor, 202, false, "ALL", false);
        assertTrue(cached.isCached());
        verify(aiProvider, times(1)).summarizePerformanceTrends(any());

        // refresh=true bypasses cache
        AiPerformanceSummaryResponse refreshed = service.getPerformanceTrendSummary(instructor, 202, true, "ALL", false);
        assertFalse(refreshed.isCached());
        verify(aiProvider, times(2)).summarizePerformanceTrends(any());

        // FR-I55 review gate: EDIT -> ACCEPT
        AiPerformanceSummaryReviewRequest editReq = new AiPerformanceSummaryReviewRequest();
        editReq.setDecision("EDIT");
        editReq.setInstructorNotes("Focus Tuesday lecture on Raft log replication.");
        AiPerformanceSummaryResponse edited = service.reviewPerformanceSummary(instructor, refreshed.getSummaryId(), editReq);
        assertEquals("DRAFT", edited.getReviewStatus());
        assertEquals("Focus Tuesday lecture on Raft log replication.", edited.getInstructorNotes());

        AiPerformanceSummaryReviewRequest acceptReq = new AiPerformanceSummaryReviewRequest();
        acceptReq.setDecision("ACCEPT");
        AiPerformanceSummaryResponse accepted = service.reviewPerformanceSummary(instructor, refreshed.getSummaryId(), acceptReq);
        assertEquals("ACCEPTED", accepted.getReviewStatus());
        assertNotNull(accepted.getReviewedAt());
        assertEquals("AI-generated", accepted.getLabel());
    }
}
