package com.olp.service;

import com.olp.dto.CourseProgressResponse;
import com.olp.controller.StudentPerformanceController;
import org.springframework.security.access.prepost.PreAuthorize;
import com.olp.dto.StudentPerformanceDtos.*;
import com.olp.entity.*;
import com.olp.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudentPerformanceServiceTest {
    @Mock StudentPerformanceReadRepository read;
    @Mock UserRepository users;
    @Mock CourseProgressService progress;
    @Mock QuizAttemptAnswerRepository quizAnswers;
    @Mock ExamAttemptAnswerRepository examAnswers;
    @Mock ExamQuestionRepository examQuestions;
    @InjectMocks StudentPerformanceService service;

    private User student() {
        User u = new User(); u.setId(5); u.setRole("STUDENT"); return u;
    }
    private Course course() {
        Course c = new Course(); c.setId(22); c.setTitle("Networks"); return c;
    }
    private QuizAttempt quizAttempt(boolean published) {
        Quiz q = new Quiz(); q.setId(12); q.setCourse(course()); q.setTitle("Quiz A");
        q.setTotalMarks(new BigDecimal("20")); q.setResultsPublished(published);
        QuizAttempt a = new QuizAttempt(); a.setId(55); a.setQuiz(q);
        a.setSubmittedAt(LocalDateTime.of(2026,11,1,10,0));
        a.setObtainedMarks(new BigDecimal("15")); a.setIsPublished(published);
        return a;
    }
    private ExamAttempt examAttempt(boolean published) {
        Exam e = new Exam(); e.setId(13); e.setCourse(course()); e.setTitle("Final");
        e.setMaxMarks(new BigDecimal("100")); e.setResultsPublished(published);
        ExamAttempt a = new ExamAttempt(); a.setId(56); a.setExam(e);
        a.setSubmittedAt(LocalDateTime.of(2026,11,2,10,0));
        a.setObtainedMarks(new BigDecimal("80")); a.setIsPublished(published);
        return a;
    }
    private void emptyHistory() {
        when(read.exams(5)).thenReturn(List.of());
        when(read.quizzes(5)).thenReturn(List.of());
        when(read.assignments(5)).thenReturn(List.of());
    }

    @Test void controllerUsesCorrectLowercaseStudentRole() {
        PreAuthorize annotation = StudentPerformanceController.class.getAnnotation(PreAuthorize.class);
        assertNotNull(annotation);
        assertEquals("hasRole('student')", annotation.value());
    }

    @Test void rejectsNonStudent() {
        User u=student(); u.setRole("ADMIN");
        assertThrows(AccessDeniedException.class, () -> service.history(u,null));
    }
    @Test void onlyStudentMayAuthenticate() {
        User u=student();u.setRole("INSTRUCTOR");
        var auth=new UsernamePasswordAuthenticationToken(u,"",List.of());
        assertThrows(AccessDeniedException.class, () -> service.resolveStudent(auth));
    }
    @Test void omitsUnpublishedScores() {
        when(read.exams(5)).thenReturn(List.of(examAttempt(false)));
        when(read.quizzes(5)).thenReturn(List.of(quizAttempt(false)));
        when(read.assignments(5)).thenReturn(List.of());
        assertTrue(service.history(student(),null).isEmpty());
    }
    @Test void exposesPublishedExamAndQuizMarks() {
        when(read.exams(5)).thenReturn(List.of(examAttempt(true)));
        when(read.quizzes(5)).thenReturn(List.of(quizAttempt(true)));
        when(read.assignments(5)).thenReturn(List.of());
        List<Result> rows=service.history(student(),null);
        assertEquals(2,rows.size());
        assertEquals("EXAM",rows.get(0).type());
        assertEquals(80.0,rows.get(0).percentage());
        assertEquals(75.0,rows.get(1).percentage());
    }
    @Test void rejectsOtherCourseRequest() {
        when(read.existsByStudentIdAndCourseId(5,99)).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> service.history(student(),99));
    }
    @Test void overviewUsesExistingLectureProgress() {
        Course c=course();Enrollment e=new Enrollment();e.setCourse(c);e.setStudent(student());
        when(read.enrollments(5)).thenReturn(List.of(e));
        emptyHistory();
        when(progress.getCourseProgress(5,22)).thenReturn(
                new CourseProgressResponse(22,3,4,75.0,List.of(1,2,3)));
        Overview o=service.overview(student());
        assertEquals(1,o.enrolledCourseCount());
        assertEquals(75.0,o.averageCourseCompletionPercentage());
        assertNull(o.averageAssessmentPercentage());
    }
    @Test void identifiesLowScoringTopicsFromPublishedQuizzes() {
        QuizAttempt a=quizAttempt(true);
        when(read.quizzes(5)).thenReturn(List.of(a));
        when(read.exams(5)).thenReturn(List.of());
        Question q = new Question(); q.setTopic("Routing");
        QuizAttemptAnswer ans=new QuizAttemptAnswer();ans.setQuestion(q);
        ans.setAwardedMarks(new BigDecimal("3"));ans.setMaxMarks(new BigDecimal("10"));
        when(quizAnswers.findByAttemptId(55)).thenReturn(List.of(ans));
        List<Topic> topics=service.practiceTopics(student(),null);
        assertEquals(1,topics.size());
        assertEquals("Routing",topics.get(0).topic());
        assertEquals(30.0,topics.get(0).percentage());
        assertTrue(topics.get(0).needsPractice());
    }
    @Test void trendIsChronologicalAndCalculatesRunningAverage() {
        when(read.exams(5)).thenReturn(List.of(examAttempt(true)));
        when(read.quizzes(5)).thenReturn(List.of(quizAttempt(true)));
        when(read.assignments(5)).thenReturn(List.of());
        List<TrendPoint> points=service.trend(student(),null);
        assertEquals(2,points.size());
        assertEquals(75.0,points.get(0).runningAveragePercentage());
        assertEquals(77.5,points.get(1).runningAveragePercentage());
    }

    @Test
    void coversAssignmentsTopicsFromExamsEnrollmentFilterOverviewAndResolveStudent() {
        // resolveStudent by email String + not found
        when(users.findByEmail("stu@olp.com")).thenReturn(Optional.of(student()));
        User resolved = service.resolveStudent(new UsernamePasswordAuthenticationToken("stu@olp.com", "pw", List.of()));
        assertEquals(5, resolved.getId());
        when(users.findByEmail("missing@olp.com")).thenReturn(Optional.empty());
        assertThrows(com.olp.exception.InvalidCredentialsException.class,
                () -> service.resolveStudent(new UsernamePasswordAuthenticationToken("missing@olp.com", "pw", List.of())));

        // Empty overview returns null completionAverage
        when(read.enrollments(5)).thenReturn(List.of());
        emptyHistory();
        Overview emptyOv = service.overview(student());
        assertEquals(0, emptyOv.enrolledCourseCount());
        assertNull(emptyOv.averageCourseCompletionPercentage());

        // Visible assignment + invisible assignments (unpublished, withheld, null marks)
        Course c1 = course();
        Course c2 = new Course(); c2.setId(99); c2.setTitle("Other");
        Assignment a1 = new Assignment(); a1.setId(70); a1.setCourse(c1); a1.setTitle("HW1");
        a1.setMaxMarks(new BigDecimal("50")); a1.setResultsPublished(true); a1.setResultsWithheld(false);
        AssignmentSubmission subVisible = new AssignmentSubmission();
        subVisible.setId(801); subVisible.setAssignment(a1); subVisible.setAwardedMarks(new BigDecimal("45"));
        subVisible.setSubmittedAt(LocalDateTime.of(2026, 11, 5, 12, 0)); subVisible.setIsPublished(true);

        AssignmentSubmission subWithheld = new AssignmentSubmission();
        Assignment aWithheld = new Assignment(); aWithheld.setId(71); aWithheld.setCourse(c1); aWithheld.setResultsPublished(true); aWithheld.setResultsWithheld(true);
        subWithheld.setId(802); subWithheld.setAssignment(aWithheld); subWithheld.setAwardedMarks(new BigDecimal("10"));
        subWithheld.setSubmittedAt(LocalDateTime.of(2026, 11, 5, 12, 0)); subWithheld.setIsPublished(true);

        Assignment aOther = new Assignment(); aOther.setId(72); aOther.setCourse(c2); aOther.setTitle("HW2");
        aOther.setMaxMarks(new BigDecimal("20")); aOther.setResultsPublished(true); aOther.setResultsWithheld(false);
        AssignmentSubmission subOtherCourse = new AssignmentSubmission();
        subOtherCourse.setId(803); subOtherCourse.setAssignment(aOther); subOtherCourse.setAwardedMarks(new BigDecimal("20"));
        subOtherCourse.setSubmittedAt(LocalDateTime.of(2026, 11, 6, 12, 0)); subOtherCourse.setIsPublished(true);

        when(read.existsByStudentIdAndCourseId(5, 22)).thenReturn(true);
        when(read.exams(5)).thenReturn(List.of(examAttempt(true)));
        when(read.quizzes(5)).thenReturn(List.of(quizAttempt(true)));
        when(read.assignments(5)).thenReturn(List.of(subVisible, subWithheld, subOtherCourse));

        List<Result> filtered = service.history(student(), 22);
        assertEquals(3, filtered.size()); // exam + quiz + HW1, excluding withheld and c2
        assertTrue(filtered.stream().anyMatch(r -> "ASSIGNMENT".equals(r.type()) && r.percentage() == 90.0));

        // practiceTopics pulling from ExamAttemptAnswer + ExamQuestion & threshold check (>= 60 -> needsPractice=false)
        Question qExamGood = new Question(); qExamGood.setId(301); qExamGood.setTopic("TCP"); qExamGood.setDefaultMarks(new BigDecimal("10"));
        ExamAttemptAnswer eAnsGood = new ExamAttemptAnswer(examAttempt(true), qExamGood, "ans", LocalDateTime.now());
        eAnsGood.setMarksAwarded(new BigDecimal("8"));
        ExamQuestion eq = new ExamQuestion(); eq.setQuestion(qExamGood); eq.setMarks(new BigDecimal("10"));

        Question qExamLow = new Question(); qExamLow.setId(302); qExamLow.setTopic("UDP"); qExamLow.setDefaultMarks(new BigDecimal("10"));
        ExamAttemptAnswer eAnsLow = new ExamAttemptAnswer(examAttempt(true), qExamLow, "ans", LocalDateTime.now());
        eAnsLow.setMarksAwarded(new BigDecimal("4"));

        when(quizAnswers.findByAttemptId(55)).thenReturn(List.of());
        when(examAnswers.findAnswers(56)).thenReturn(List.of(eAnsGood, eAnsLow));
        when(examQuestions.findByExamIdAndQuestionId(13, 301)).thenReturn(Optional.of(eq));
        when(examQuestions.findByExamIdAndQuestionId(13, 302)).thenReturn(Optional.empty()); // fallback to defaultMarks

        List<Topic> allTopics = service.topics(student(), 22);
        assertEquals(2, allTopics.size());
        assertEquals("UDP", allTopics.get(0).topic()); // 40.0 < 60
        assertTrue(allTopics.get(0).needsPractice());
        assertEquals("TCP", allTopics.get(1).topic()); // 80.0 >= 60
        assertFalse(allTopics.get(1).needsPractice());
    }
}
