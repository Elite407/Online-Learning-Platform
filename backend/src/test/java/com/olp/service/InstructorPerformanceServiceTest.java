package com.olp.service;

import com.olp.dto.AssessmentPerformanceSummaryDto;
import com.olp.dto.CourseAssessmentsOverviewResponse;
import com.olp.dto.PageResponse;
import com.olp.dto.StudentAssessmentPerformanceDto;
import com.olp.dto.StudentCoursePerformanceReport;
import com.olp.entity.Course;
import com.olp.entity.Enrollment;
import com.olp.entity.Exam;
import com.olp.entity.ExamAttempt;
import com.olp.entity.Quiz;
import com.olp.entity.QuizAttempt;
import com.olp.entity.QuizAttemptStatus;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.EnrollmentRepository;
import com.olp.repository.ExamAttemptRepository;
import com.olp.repository.ExamRepository;
import com.olp.repository.QuizAttemptRepository;
import com.olp.repository.QuizRepository;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InstructorPerformanceServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseInstructorRepository courseInstructorRepository;
    @Mock private QuizRepository quizRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private ExamRepository examRepository;
    @Mock private ExamAttemptRepository examAttemptRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private UserRepository userRepository;

    private InstructorPerformanceService service;
    private User instructor;
    private User outsider;
    private User admin;
    private User s1;
    private User s2;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new InstructorPerformanceService(
                courseRepository, courseInstructorRepository, quizRepository, quizAttemptRepository,
                examRepository, examAttemptRepository, enrollmentRepository, userRepository
        );
        instructor = new User("Dr. Ada", "ada@olp.test", "hash", "instructor");
        instructor.setId(1);
        outsider = new User("Other", "other@olp.test", "hash", "instructor");
        outsider.setId(2);
        admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(3);
        s1 = new User("Alice", "alice@olp.test", "hash", "student");
        s1.setId(10);
        s2 = new User("Bob", "bob@olp.test", "hash", "student");
        s2.setId(11);
        course = new Course(instructor, "Systems", "Desc", (com.olp.entity.CourseStatus) null);
        course.setId(100);
    }

    private Quiz quiz(Integer id, String title, String totalMarks, String passingMarks) {
        Quiz q = new Quiz();
        q.setId(id);
        q.setCourse(course);
        q.setTitle(title);
        q.setTotalMarks(new BigDecimal(totalMarks));
        q.setPassingMarks(passingMarks != null ? new BigDecimal(passingMarks) : null);
        return q;
    }

    private Exam exam(Integer id, String title, String maxMarks, String passingMarks) {
        Exam e = new Exam();
        e.setId(id);
        e.setCourse(course);
        e.setTitle(title);
        e.setMaxMarks(new BigDecimal(maxMarks));
        e.setPassingMarks(passingMarks != null ? new BigDecimal(passingMarks) : null);
        return e;
    }

    private QuizAttempt quizAttempt(Integer id, Quiz q, User student, int attemptNo, String marks) {
        QuizAttempt a = new QuizAttempt();
        a.setId(id);
        a.setQuiz(q);
        a.setStudent(student);
        a.setAttemptNumber(attemptNo);
        a.setObtainedMarks(marks != null ? new BigDecimal(marks) : null);
        a.setStatus(QuizAttemptStatus.SUBMITTED);
        a.setIsPublished(true);
        a.setSubmittedAt(LocalDateTime.of(2026, 11, 10, 12, attemptNo));
        return a;
    }

    private ExamAttempt examAttempt(Integer id, Exam e, User student, int attemptNo, String marks) {
        ExamAttempt a = new ExamAttempt();
        a.setId(id);
        a.setExam(e);
        a.setStudent(student);
        a.setAttemptNumber(attemptNo);
        a.setObtainedMarks(marks != null ? new BigDecimal(marks) : null);
        a.setStatus("GRADED");
        a.setIsPublished(true);
        a.setSubmittedAt(LocalDateTime.of(2026, 11, 12, 14, attemptNo));
        return a;
    }

    @Test
    void resolveUserAndAccessControl_validateAuthCourseAndRoles() {
        assertThrows(InvalidCredentialsException.class, () -> service.resolveUser(null));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken(instructor, null)));
        when(userRepository.findByEmail("ada@olp.test")).thenReturn(Optional.of(instructor));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken("ada@olp.test", null)));
        when(userRepository.findByEmail("missing@olp.test")).thenReturn(Optional.empty());
        assertThrows(InvalidCredentialsException.class,
                () -> service.resolveUser(new UsernamePasswordAuthenticationToken("missing@olp.test", null)));

        assertThrows(IllegalArgumentException.class, () -> service.getCourseAssessmentsOverview(null, instructor));
        assertThrows(InvalidCredentialsException.class, () -> service.getCourseAssessmentsOverview(100, null));

        when(courseRepository.findById(999)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getCourseAssessmentsOverview(999, instructor));

        when(courseRepository.findById(100)).thenReturn(Optional.of(course));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(100, 2)).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> service.getCourseAssessmentsOverview(100, outsider));

        // Co-instructor granted access
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(100, 2)).thenReturn(true);
        when(quizRepository.findByCourseIdOrderByCreatedAtDesc(100)).thenReturn(List.of());
        when(examRepository.findByCourseId(100)).thenReturn(List.of());
        CourseAssessmentsOverviewResponse empty = service.getCourseAssessmentsOverview(100, outsider);
        assertNull(empty.getOverallAveragePassRate());
        assertEquals(0, empty.getTotalAssessments());
    }

    @Test
    void overviewAndIndividualSummaries_computeAggregateStatsBucketsAndPassRates() {
        when(courseRepository.findById(100)).thenReturn(Optional.of(course));
        Quiz q = quiz(1, "Quiz 1", "100.00", "40.00");
        Exam e = exam(2, "Final Exam", "100.00", null); // defaults passing to 50.0
        Exam eEmpty = exam(3, "Empty Exam", "50.00", "25.00");

        when(quizRepository.findByCourseIdOrderByCreatedAtDesc(100)).thenReturn(List.of(q));
        when(examRepository.findByCourseId(100)).thenReturn(List.of(e, eEmpty));

        // Quiz attempts span all 5 score buckets: 15%, 35%, 55%, 75%, 95%
        when(quizAttemptRepository.findPublishedAttemptsByQuizId(1)).thenReturn(List.of(
                quizAttempt(1, q, s1, 1, "15.0"),
                quizAttempt(2, q, s1, 2, "55.0"),
                quizAttempt(3, q, s2, 1, "35.0"),
                quizAttempt(4, q, s2, 2, "75.0"),
                quizAttempt(5, q, s2, 3, "95.0")
        ));
        // Exam attempts: s1 gets 30 (fail), s2 gets 70 (pass) -> 50% pass rate
        when(examAttemptRepository.findPublishedAttemptsByExamId(2)).thenReturn(List.of(
                examAttempt(10, e, s1, 1, "30.0"),
                examAttempt(11, e, s2, 1, "70.0")
        ));
        when(examAttemptRepository.findPublishedAttemptsByExamId(3)).thenReturn(List.of());

        CourseAssessmentsOverviewResponse overview = service.getCourseAssessmentsOverview(100, instructor);
        assertEquals(3, overview.getTotalAssessments());
        // Quiz pass rate = 100% (s1 best=55 >=40, s2 best=95 >=40), Exam pass rate = 50% -> avg 75.0%
        assertEquals(75.0, overview.getOverallAveragePassRate());

        AssessmentPerformanceSummaryDto qSummary = overview.getAssessments().get(0);
        assertTrue(qSummary.isResultsPublished());
        assertEquals(5, qSummary.getTotalPublishedAttempts());
        assertEquals(2, qSummary.getUniqueStudents());
        assertEquals(95.0, qSummary.getHighestMarks());
        assertEquals(15.0, qSummary.getLowestMarks());
        assertEquals(55.0, qSummary.getAverageMarks());
        assertEquals(1L, qSummary.getScoreDistribution().get("0-20%"));
        assertEquals(1L, qSummary.getScoreDistribution().get("21-40%"));
        assertEquals(1L, qSummary.getScoreDistribution().get("41-60%"));
        assertEquals(1L, qSummary.getScoreDistribution().get("61-80%"));
        assertEquals(1L, qSummary.getScoreDistribution().get("81-100%"));

        AssessmentPerformanceSummaryDto emptySummary = overview.getAssessments().get(2);
        assertFalse(emptySummary.isResultsPublished());
        assertNull(emptySummary.getAverageMarks());

        when(quizRepository.findById(1)).thenReturn(Optional.of(q));
        when(examRepository.findByIdAndCourseId(2, 100)).thenReturn(Optional.of(e));
        assertEquals(2L, service.getAssessmentSummary(100, "EXAM", 2, admin).getTotalPublishedAttempts());
        assertEquals(5L, service.getAssessmentSummary(100, "QUIZ", 1, admin).getTotalPublishedAttempts());
    }

    @Test
    void paginatedStudentStatsAndIndividualCourseReport_filterSortPaginateAndAggregate() {
        when(courseRepository.findById(100)).thenReturn(Optional.of(course));
        Quiz q = quiz(1, "Quiz 1", "100.00", "40.00");
        Exam e = exam(2, "Final Exam", "100.00", "50.00");

        when(quizRepository.findById(1)).thenReturn(Optional.of(q));
        when(examRepository.findByIdAndCourseId(2, 100)).thenReturn(Optional.of(e));
        when(quizAttemptRepository.findPublishedAttemptsByQuizId(1)).thenReturn(List.of(
                quizAttempt(1, q, s1, 1, "60.0"),
                quizAttempt(2, q, s2, 1, "90.0")
        ));
        when(examAttemptRepository.findPublishedAttemptsByExamId(2)).thenReturn(List.of(
                examAttempt(3, e, s1, 1, "40.0"),
                examAttempt(4, e, s2, 1, "80.0")
        ));

        PageResponse<StudentAssessmentPerformanceDto> quizPage =
                service.getStudentsPerformanceForAssessment(100, "QUIZ", 1, "bob", 0, 10, instructor);
        assertEquals(1L, quizPage.getTotalElements());
        assertEquals("Bob", quizPage.getContent().get(0).getStudentName());
        assertTrue(quizPage.getContent().get(0).isPassed());

        // Past-end page returns empty content cleanly
        PageResponse<StudentAssessmentPerformanceDto> examEmptyPage =
                service.getStudentsPerformanceForAssessment(100, "EXAM", 2, null, 5, 1, instructor);
        assertTrue(examEmptyPage.getContent().isEmpty());
        assertTrue(examEmptyPage.isLast());

        when(userRepository.findById(10)).thenReturn(Optional.of(s1));
        when(quizAttemptRepository.findPublishedAttemptsByQuizIdAndStudentId(1, 10))
                .thenReturn(List.of(quizAttempt(1, q, s1, 1, "60.0")));
        when(examAttemptRepository.findPublishedAttemptsByExamIdAndStudentId(2, 10))
                .thenReturn(List.of(examAttempt(3, e, s1, 1, "40.0")));

        assertEquals(60.0, service.getStudentAttemptsForAssessment(100, "QUIZ", 1, 10, instructor).getBestMarks());
        assertEquals(40.0, service.getStudentAttemptsForAssessment(100, "EXAM", 2, 10, instructor).getBestMarks());

        when(enrollmentRepository.findByStudentIdAndCourseId(10, 100)).thenReturn(Optional.of(new Enrollment(s1, course)));
        when(quizRepository.findByCourseIdOrderByCreatedAtDesc(100)).thenReturn(List.of(q));
        when(examRepository.findByCourseId(100)).thenReturn(List.of(e));

        StudentCoursePerformanceReport report = service.getStudentCoursePerformanceReport(100, 10, instructor);
        assertEquals(1, report.getQuizzesAttempted());
        assertEquals(1, report.getQuizzesPassed());
        assertEquals(1, report.getExamsAttempted());
        assertEquals(0, report.getExamsPassed());
        assertEquals(50.0, report.getOverallAveragePercentage());
        assertEquals(2, report.getAssessments().size());
    }
}
