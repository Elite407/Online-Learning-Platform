package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.event.ExamScheduledEvent;
import com.olp.exception.ExamIneligibleException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for ExamService (FR-I25, Step 38).
 * Tests server-side eligibility verification (DR-ED07), server-authoritative timer enforcement (DR-ED06),
 * notification event publishing, question linking, and attempt management.
 */
@ExtendWith(MockitoExtension.class)
class ExamServiceTest {

    @Mock
    private ExamRepository examRepository;

    @Mock
    private ExamQuestionRepository examQuestionRepository;

    @Mock
    private ExamAttemptRepository examAttemptRepository;

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private CourseInstructorRepository courseInstructorRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private CoursePrerequisiteRepository coursePrerequisiteRepository;

    @Mock
    private CourseProgressService courseProgressService;

    @Mock
    private QuestionRepository questionRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private ExamService examService;

    private User instructor;
    private User student;
    private User unauthorizedInstructor;
    private Course course;
    private Exam standardExam;

    private final LocalDateTime baseNow = LocalDateTime.of(2026, 11, 20, 10, 0, 0);

    @BeforeEach
    void setUp() {
        examService = new ExamService(
                examRepository,
                examQuestionRepository,
                examAttemptRepository,
                courseRepository,
                courseInstructorRepository,
                enrollmentRepository,
                coursePrerequisiteRepository,
                courseProgressService,
                questionRepository,
                userRepository,
                eventPublisher
        );

        Clock fixedClock = Clock.fixed(baseNow.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        examService.setClock(fixedClock);

        instructor = new User("Prof. Turing", "turing@olp.com", "hash", "instructor", "active");
        instructor.setId(10);

        unauthorizedInstructor = new User("Dr. Unknown", "unknown@olp.com", "hash", "instructor", "active");
        unauthorizedInstructor.setId(99);

        student = new User("Student Bob", "bob@olp.com", "hash", "student", "active");
        student.setId(20);

        course = new Course();
        course.setId(100);
        course.setTitle("Distributed Systems");
        course.setInstructor(instructor);

        standardExam = new Exam(
                course,
                instructor,
                "Midterm Examination",
                "Covers Modules 1-4",
                "No calculators allowed",
                baseNow.minusHours(1), // started at 09:00
                baseNow.plusHours(5),  // ends at 15:00
                60,                    // 60 minutes duration
                "UTC",
                new BigDecimal("100.00"),
                new BigDecimal("40.00"),
                1,                     // 1 attempt max
                new BigDecimal("75.00"), // 75% progress required
                true,                  // require prereqs
                true,                  // require enrollment
                "SCHEDULED"
        );
        standardExam.setId(1);
    }

    @Test
    void testCreateExam_Success_PublishesEvent() {
        ExamCreateRequest request = new ExamCreateRequest();
        request.setCourseId(100);
        request.setTitle("Final Exam");
        request.setDescription("Comprehensive final");
        request.setStartWindow(baseNow.plusDays(1));
        request.setEndWindow(baseNow.plusDays(1).plusHours(4));
        request.setDurationMinutes(90);
        request.setMaxMarks(new BigDecimal("100.00"));
        request.setQuestionIds(List.of(201, 202));

        Question q1 = new Question();
        q1.setId(201);
        q1.setQuestionText("What is Paxos?");
        q1.setDefaultMarks(new BigDecimal("10.00"));

        Question q2 = new Question();
        q2.setId(202);
        q2.setQuestionText("Explain Raft consensus.");
        q2.setDefaultMarks(new BigDecimal("15.00"));

        when(courseRepository.findById(100)).thenReturn(Optional.of(course));
        when(questionRepository.findById(201)).thenReturn(Optional.of(q1));
        when(questionRepository.findById(202)).thenReturn(Optional.of(q2));
        when(examRepository.save(any(Exam.class))).thenAnswer(invocation -> {
            Exam e = invocation.getArgument(0);
            e.setId(5);
            return e;
        });

        ExamResponse response = examService.createExam(instructor, request);

        assertNotNull(response);
        assertEquals(5, response.getId());
        assertEquals("Final Exam", response.getTitle());
        assertEquals(90, response.getDurationMinutes());

        verify(examQuestionRepository, times(2)).save(any(ExamQuestion.class));

        ArgumentCaptor<ExamScheduledEvent> eventCaptor = ArgumentCaptor.forClass(ExamScheduledEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        ExamScheduledEvent event = eventCaptor.getValue();
        assertEquals(5, event.getExamId());
        assertEquals(100, event.getCourseId());
        assertEquals("Final Exam", event.getTitle());
        assertEquals(90, event.getDurationMinutes());
    }

    @Test
    void testCreateExam_UnauthorizedInstructor_ThrowsAccessDenied() {
        ExamCreateRequest request = new ExamCreateRequest();
        request.setCourseId(100);
        request.setTitle("Unauthorized Exam");
        request.setStartWindow(baseNow.plusDays(1));
        request.setEndWindow(baseNow.plusDays(1).plusHours(2));

        when(courseRepository.findById(100)).thenReturn(Optional.of(course));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(100, 99)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> examService.createExam(unauthorizedInstructor, request));
        verify(examRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void testCreateExam_InvalidWindow_ThrowsIllegalArgument() {
        ExamCreateRequest request = new ExamCreateRequest();
        request.setCourseId(100);
        request.setTitle("Invalid Time Exam");
        request.setStartWindow(baseNow.plusHours(2));
        request.setEndWindow(baseNow.plusHours(1)); // end before start!

        assertThrows(IllegalArgumentException.class, () -> examService.createExam(instructor, request));
    }

    @Test
    void testEligibility_Eligible() {
        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 100)).thenReturn(true);
        when(coursePrerequisiteRepository.findByCourseIdOrderByIdAsc(100)).thenReturn(Collections.emptyList());
        when(courseProgressService.getCourseProgress(20, 100))
                .thenReturn(new CourseProgressResponse(100, 8, 10, 80.0, List.of()));
        when(examAttemptRepository.countByExamIdAndStudentId(1, 20)).thenReturn(0L);

        ExamEligibilityResponse eligibility = examService.checkEligibility(student, 1);

        assertTrue(eligibility.getIsEligible());
        assertNull(eligibility.getDenialReason());
        assertEquals(1, eligibility.getExamId());
        assertEquals(20, eligibility.getStudentId());
        assertEquals(0, eligibility.getAttemptsUsed());
    }

    @Test
    void testEligibility_Denial_NotEnrolled() {
        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 100)).thenReturn(false);

        ExamEligibilityResponse eligibility = examService.checkEligibility(student, 1);

        assertFalse(eligibility.getIsEligible());
        assertEquals("NOT_ENROLLED", eligibility.getDenialReason());
        assertTrue(eligibility.getDenialMessage().contains("not enrolled"));
    }

    @Test
    void testEligibility_Denial_BelowMinProgress() {
        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 100)).thenReturn(true);
        when(coursePrerequisiteRepository.findByCourseIdOrderByIdAsc(100)).thenReturn(Collections.emptyList());
        when(courseProgressService.getCourseProgress(20, 100))
                .thenReturn(new CourseProgressResponse(100, 5, 10, 50.0, List.of()));

        ExamEligibilityResponse eligibility = examService.checkEligibility(student, 1);

        assertFalse(eligibility.getIsEligible());
        assertEquals("BELOW_MIN_PROGRESS", eligibility.getDenialReason());
        assertTrue(eligibility.getDenialMessage().contains("below required minimum"));
    }

    @Test
    void testEligibility_Denial_PrerequisiteUnmet() {
        Course reqCourse = new Course();
        reqCourse.setId(50);
        reqCourse.setTitle("Introduction to Operating Systems");

        CoursePrerequisite prereq = new CoursePrerequisite(course, "COURSE", reqCourse, "OS Prerequisite", "Must complete OS");

        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 100)).thenReturn(true);
        when(coursePrerequisiteRepository.findByCourseIdOrderByIdAsc(100)).thenReturn(List.of(prereq));
        when(courseProgressService.getCourseProgress(20, 50))
                .thenReturn(new CourseProgressResponse(50, 4, 10, 40.0, List.of())); // only 40%

        ExamEligibilityResponse eligibility = examService.checkEligibility(student, 1);

        assertFalse(eligibility.getIsEligible());
        assertEquals("PREREQUISITE_UNMET", eligibility.getDenialReason());
        assertTrue(eligibility.getDenialMessage().contains("Prerequisite course incomplete"));
    }

    @Test
    void testEligibility_Denial_BeforeStartWindow() {
        standardExam.setStartWindow(baseNow.plusHours(2));
        standardExam.setEndWindow(baseNow.plusHours(6));

        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 100)).thenReturn(true);
        when(coursePrerequisiteRepository.findByCourseIdOrderByIdAsc(100)).thenReturn(Collections.emptyList());
        when(courseProgressService.getCourseProgress(20, 100))
                .thenReturn(new CourseProgressResponse(100, 10, 10, 100.0, List.of()));

        ExamEligibilityResponse eligibility = examService.checkEligibility(student, 1);

        assertFalse(eligibility.getIsEligible());
        assertEquals("BEFORE_START_WINDOW", eligibility.getDenialReason());
        assertTrue(eligibility.getDenialMessage().contains("has not opened yet"));
    }

    @Test
    void testEligibility_Denial_AfterEndWindow() {
        standardExam.setStartWindow(baseNow.minusHours(4));
        standardExam.setEndWindow(baseNow.minusHours(1)); // closed at 09:00

        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 100)).thenReturn(true);
        when(coursePrerequisiteRepository.findByCourseIdOrderByIdAsc(100)).thenReturn(Collections.emptyList());
        when(courseProgressService.getCourseProgress(20, 100))
                .thenReturn(new CourseProgressResponse(100, 10, 10, 100.0, List.of()));

        ExamEligibilityResponse eligibility = examService.checkEligibility(student, 1);

        assertFalse(eligibility.getIsEligible());
        assertEquals("AFTER_END_WINDOW", eligibility.getDenialReason());
        assertTrue(eligibility.getDenialMessage().contains("closed at"));
    }

    @Test
    void testEligibility_Denial_MaxAttemptsExhausted() {
        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 100)).thenReturn(true);
        when(coursePrerequisiteRepository.findByCourseIdOrderByIdAsc(100)).thenReturn(Collections.emptyList());
        when(courseProgressService.getCourseProgress(20, 100))
                .thenReturn(new CourseProgressResponse(100, 10, 10, 100.0, List.of()));
        when(examAttemptRepository.countByExamIdAndStudentId(1, 20)).thenReturn(1L);

        ExamEligibilityResponse eligibility = examService.checkEligibility(student, 1);

        assertFalse(eligibility.getIsEligible());
        assertEquals("MAX_ATTEMPTS_EXHAUSTED", eligibility.getDenialReason());
        assertTrue(eligibility.getDenialMessage().contains("exhausted"));
    }

    @Test
    void testStartExam_Success_EnforcesServerAuthoritativeTimer() {
        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(examAttemptRepository.findActiveAttempts(1, 20)).thenReturn(Collections.emptyList());
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 100)).thenReturn(true);
        when(coursePrerequisiteRepository.findByCourseIdOrderByIdAsc(100)).thenReturn(Collections.emptyList());
        when(courseProgressService.getCourseProgress(20, 100))
                .thenReturn(new CourseProgressResponse(100, 10, 10, 100.0, List.of()));
        when(examAttemptRepository.countByExamIdAndStudentId(1, 20)).thenReturn(0L);

        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(invocation -> {
            ExamAttempt a = invocation.getArgument(0);
            a.setId(101);
            return a;
        });

        ExamStartResponse response = examService.startExam(student, 1);

        assertNotNull(response);
        assertEquals(101, response.getAttemptId());
        assertEquals(1, response.getExamId());
        assertEquals(baseNow, response.getStartedAt());
        // Duration is 60 minutes, baseNow is 10:00, endWindow is 15:00 -> expiresAt is 11:00
        assertEquals(baseNow.plusMinutes(60), response.getExpiresAt());
        assertEquals(3600L, response.getRemainingSeconds());
        assertEquals("IN_PROGRESS", response.getStatus());
    }

    @Test
    void testStartExam_ClampsExpiresAtToEndWindow() {
        // Exam duration is 60 minutes, but window ends in 30 minutes (at 10:30)
        standardExam.setEndWindow(baseNow.plusMinutes(30));

        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(examAttemptRepository.findActiveAttempts(1, 20)).thenReturn(Collections.emptyList());
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 100)).thenReturn(true);
        when(coursePrerequisiteRepository.findByCourseIdOrderByIdAsc(100)).thenReturn(Collections.emptyList());
        when(courseProgressService.getCourseProgress(20, 100))
                .thenReturn(new CourseProgressResponse(100, 10, 10, 100.0, List.of()));
        when(examAttemptRepository.countByExamIdAndStudentId(1, 20)).thenReturn(0L);

        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(invocation -> {
            ExamAttempt a = invocation.getArgument(0);
            a.setId(102);
            return a;
        });

        ExamStartResponse response = examService.startExam(student, 1);

        assertNotNull(response);
        // Clamped to endWindow (10:30) instead of 11:00!
        assertEquals(baseNow.plusMinutes(30), response.getExpiresAt());
        assertEquals(1800L, response.getRemainingSeconds());
    }

    @Test
    void testStartExam_Ineligible_ThrowsExamIneligibleException() {
        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(examAttemptRepository.findActiveAttempts(1, 20)).thenReturn(Collections.emptyList());
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 100)).thenReturn(false);

        ExamIneligibleException ex = assertThrows(ExamIneligibleException.class, () -> examService.startExam(student, 1));
        assertEquals("NOT_ENROLLED", ex.getReason());
        verify(examAttemptRepository, never()).save(any());
    }

    @Test
    void testStartExam_ResumesActiveAttempt() {
        ExamAttempt active = new ExamAttempt(standardExam, student, 1, baseNow.minusMinutes(15), baseNow.plusMinutes(45));
        active.setId(999);

        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(examAttemptRepository.findActiveAttempts(1, 20)).thenReturn(List.of(active));

        ExamStartResponse response = examService.startExam(student, 1);

        assertNotNull(response);
        assertEquals(999, response.getAttemptId());
        assertEquals(1, response.getAttemptNumber());
        assertEquals(active.getExpiresAt(), response.getExpiresAt());
        assertEquals(45 * 60L, response.getRemainingSeconds());
        verify(examAttemptRepository, never()).save(any());
    }

    @Test
    void testUpdateExam_Success() {
        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(courseRepository.findById(100)).thenReturn(Optional.of(course));
        when(examRepository.save(any(Exam.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ExamUpdateRequest request = new ExamUpdateRequest();
        request.setTitle("Updated Title");
        request.setDurationMinutes(75);
        request.setMaxMarks(new BigDecimal("120.00"));

        ExamResponse response = examService.updateExam(instructor, 1, request);

        assertNotNull(response);
        assertEquals("Updated Title", response.getTitle());
        assertEquals(75, response.getDurationMinutes());
        assertEquals(new BigDecimal("120.00"), response.getMaxMarks());
    }

    @Test
    void testLinkQuestionsToExam_Success() {
        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(courseRepository.findById(100)).thenReturn(Optional.of(course));

        Question q = new Question();
        q.setId(301);
        q.setQuestionText("Explain Two-Phase Commit.");
        q.setDefaultMarks(new BigDecimal("5.00"));

        when(questionRepository.findById(301)).thenReturn(Optional.of(q));
        when(examQuestionRepository.save(any(ExamQuestion.class))).thenAnswer(invocation -> invocation.getArgument(0));

        List<ExamQuestionItemDto> linked = examService.linkQuestionsToExam(instructor, 1, List.of(301));

        assertEquals(1, linked.size());
        assertEquals(301, linked.get(0).getQuestionId());
        assertEquals("Explain Two-Phase Commit.", linked.get(0).getQuestionText());
        assertEquals(1, linked.get(0).getOrderIndex());
        verify(examQuestionRepository).deleteByExamId(1);
    }

    @Test
    void testUpdateExamAllFieldsGetCourseExamsAndCorrectionPolicy_KillsMappingMutants() {
        standardExam.setCreatedBy(instructor);
        standardExam.setIsRandomized(true);
        standardExam.setRandomSeed(42L);
        standardExam.setTotalSets(3);
        standardExam.setQuestionCorrectionPolicy(QuestionCorrectionPolicy.AWARD_FULL_MARKS);

        when(examRepository.findById(1)).thenReturn(Optional.of(standardExam));
        when(courseRepository.findById(100)).thenReturn(Optional.of(course));
        when(examRepository.save(any(Exam.class))).thenAnswer(inv -> inv.getArgument(0));
        when(examQuestionRepository.countByExamId(1)).thenReturn(5L);

        // Validation guards on updateExam
        ExamUpdateRequest badWindow = new ExamUpdateRequest();
        badWindow.setStartWindow(baseNow.plusDays(2));
        badWindow.setEndWindow(baseNow.plusDays(1));
        assertThrows(IllegalArgumentException.class, () -> examService.updateExam(instructor, 1, badWindow));
        standardExam.setStartWindow(baseNow.minusHours(1));
        standardExam.setEndWindow(baseNow.plusHours(5));

        ExamUpdateRequest badDuration = new ExamUpdateRequest();
        badDuration.setDurationMinutes(0);
        assertThrows(IllegalArgumentException.class, () -> examService.updateExam(instructor, 1, badDuration));

        ExamUpdateRequest badMaxMarks = new ExamUpdateRequest();
        badMaxMarks.setMaxMarks(new BigDecimal("-1"));
        assertThrows(IllegalArgumentException.class, () -> examService.updateExam(instructor, 1, badMaxMarks));

        ExamUpdateRequest badAttempts = new ExamUpdateRequest();
        badAttempts.setMaxAttempts(0);
        assertThrows(IllegalArgumentException.class, () -> examService.updateExam(instructor, 1, badAttempts));

        ExamUpdateRequest badProgress = new ExamUpdateRequest();
        badProgress.setMinProgressPercentage(new BigDecimal("101.00"));
        assertThrows(IllegalArgumentException.class, () -> examService.updateExam(instructor, 1, badProgress));

        when(examAttemptRepository.countByExamId(1)).thenReturn(1L);
        ExamUpdateRequest lockedPolicyReq = new ExamUpdateRequest();
        lockedPolicyReq.setQuestionCorrectionPolicy(QuestionCorrectionPolicy.DROP_AND_RESCALE);
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> examService.updateExam(instructor, 1, lockedPolicyReq));

        // Full update with countByExamId == 0
        when(examAttemptRepository.countByExamId(1)).thenReturn(0L);
        ExamUpdateRequest req = new ExamUpdateRequest();
        req.setTitle("  Final Comprehensive Exam  ");
        req.setDescription("  Desc  ");
        req.setInstructions("  Read all  ");
        req.setStartWindow(baseNow.minusHours(1));
        req.setEndWindow(baseNow.plusHours(5));
        req.setDurationMinutes(120);
        req.setTimeZone("Asia/Kolkata");
        req.setMaxMarks(new BigDecimal("100.00"));
        req.setPassingMarks(new BigDecimal("40.00"));
        req.setMaxAttempts(3);
        req.setMinProgressPercentage(new BigDecimal("50.00"));
        req.setRequirePrerequisites(true);
        req.setRequireEnrollment(true);
        req.setStatus("published");
        req.setQuestionCorrectionPolicy(QuestionCorrectionPolicy.DROP_AND_RESCALE);

        ExamResponse resp = examService.updateExam(instructor, 1, req);
        assertEquals(1, resp.getId());
        assertEquals(100, resp.getCourseId());
        assertEquals("Distributed Systems", resp.getCourseTitle());
        assertEquals(10, resp.getCreatedById());
        assertEquals("Prof. Turing", resp.getCreatedByName());
        assertEquals("Final Comprehensive Exam", resp.getTitle());
        assertEquals("Desc", resp.getDescription());
        assertEquals("Read all", resp.getInstructions());
        assertEquals(120, resp.getDurationMinutes());
        assertEquals("Asia/Kolkata", resp.getTimeZone());
        assertEquals(new BigDecimal("100.00"), resp.getMaxMarks());
        assertEquals(new BigDecimal("40.00"), resp.getPassingMarks());
        assertEquals(3, resp.getMaxAttempts());
        assertEquals(new BigDecimal("50.00"), resp.getMinProgressPercentage());
        assertTrue(resp.getRequirePrerequisites());
        assertTrue(resp.getRequireEnrollment());
        assertEquals("PUBLISHED", resp.getStatus());
        assertTrue(resp.getIsRandomized());
        assertEquals(42L, resp.getRandomSeed());
        assertEquals(3, resp.getTotalSets());
        assertEquals(QuestionCorrectionPolicy.DROP_AND_RESCALE, resp.getQuestionCorrectionPolicy());
        assertEquals(5, resp.getQuestionCount());
        assertTrue(resp.getIsInsideWindow());
        assertEquals(baseNow, resp.getServerTime());

        // getCourseExams for student vs instructor + getCorrectionPolicy
        when(examRepository.findByCourseId(100)).thenReturn(List.of(standardExam));
        assertEquals(1, examService.getCourseExams(student, 100).size());
        assertEquals(1, examService.getCourseExams(instructor, 100).size());

        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 100)).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> examService.getCorrectionPolicy(student, 1));
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 100)).thenReturn(true);
        QuestionCorrectionPolicyResponse policyResp = examService.getCorrectionPolicy(student, 1);
        assertEquals(QuestionCorrectionPolicy.DROP_AND_RESCALE, policyResp.getPolicy());
    }

    @Test
    void testResolveUserValidationRandomizedExamBlueprintsAndCorrectionPolicyUpdate() {
        ExamBlueprintRepository blueprintRepo = mock(ExamBlueprintRepository.class);
        ExamRandomizationService randomService = mock(ExamRandomizationService.class);
        ExamService richService = new ExamService(
                examRepository, examQuestionRepository, examAttemptRepository,
                courseRepository, courseInstructorRepository, enrollmentRepository,
                coursePrerequisiteRepository, courseProgressService, questionRepository,
                userRepository, eventPublisher, blueprintRepo, randomService
        );
        richService.setClock(Clock.fixed(baseNow.toInstant(ZoneOffset.UTC), ZoneOffset.UTC));

        assertThrows(com.olp.exception.InvalidCredentialsException.class, () -> richService.resolveUser(null));
        assertSame(instructor, richService.resolveUser(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(instructor, null)));
        when(userRepository.findByEmail("turing@olp.com")).thenReturn(Optional.of(instructor));
        assertSame(instructor, richService.resolveUser(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("turing@olp.com", null)));
        assertThrows(com.olp.exception.InvalidCredentialsException.class, () -> richService.resolveUser(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(12345, null)));

        // createExam validation checks
        assertThrows(IllegalArgumentException.class, () -> richService.createExam(instructor, null));
        ExamCreateRequest badReq = new ExamCreateRequest();
        badReq.setCourseId(100);
        badReq.setTitle(" ");
        assertThrows(IllegalArgumentException.class, () -> richService.createExam(instructor, badReq));
        badReq.setTitle("Midterm");
        badReq.setStartWindow(baseNow.plusHours(2));
        badReq.setEndWindow(baseNow.plusHours(1));
        assertThrows(IllegalArgumentException.class, () -> richService.createExam(instructor, badReq));

        // createExam with blueprints + randomization
        when(courseRepository.findById(100)).thenReturn(Optional.of(course));
        when(examRepository.save(any(Exam.class))).thenAnswer(inv -> {
            Exam e = inv.getArgument(0);
            e.setId(77);
            return e;
        });
        ExamBlueprintItemDto bpDto = new ExamBlueprintItemDto(null, "Graphs", "HARD", 2, BigDecimal.TEN, 1);
        ExamCreateRequest randCreate = new ExamCreateRequest();
        randCreate.setCourseId(100);
        randCreate.setTitle("Randomized Exam");
        randCreate.setStartWindow(baseNow.minusHours(1));
        randCreate.setEndWindow(baseNow.plusHours(3));
        randCreate.setDurationMinutes(60);
        randCreate.setIsRandomized(true);
        randCreate.setRandomSeed(99L);
        randCreate.setTotalSets(3);
        randCreate.setQuestionCorrectionPolicy(QuestionCorrectionPolicy.AWARD_FULL_MARKS);
        randCreate.setBlueprints(List.of(bpDto));

        ExamBlueprint savedBp = new ExamBlueprint(standardExam, "Graphs", "HARD", 2, BigDecimal.TEN, 1);
        when(blueprintRepo.findByExamIdOrderByOrderIndexAsc(77)).thenReturn(List.of(savedBp));

        ExamResponse createdResp = richService.createExam(instructor, randCreate);
        assertEquals(77, createdResp.getId());
        assertTrue(createdResp.getIsRandomized());
        assertEquals(3, createdResp.getTotalSets());
        assertEquals(1, createdResp.getBlueprints().size());
        verify(blueprintRepo).save(any(ExamBlueprint.class));

        // startExam randomized with blueprint & expired active attempt cleanup
        Exam randExam = new Exam(course, instructor, "Randomized Exam", null, null,
                baseNow.minusHours(1), baseNow.plusHours(3), 60, "UTC",
                new BigDecimal("100"), new BigDecimal("40"), 2, BigDecimal.ZERO, false, true, "PUBLISHED");
        randExam.setId(77);
        randExam.setIsRandomized(true);
        randExam.setRandomSeed(99L);
        randExam.setTotalSets(3);

        ExamAttempt expiredAttempt = new ExamAttempt(randExam, student, 1, baseNow.minusHours(3), baseNow.minusHours(2));
        expiredAttempt.setId(500);
        expiredAttempt.setStatus("IN_PROGRESS");

        when(examRepository.findById(77)).thenReturn(Optional.of(randExam));
        when(examAttemptRepository.findActiveAttempts(77, 20)).thenReturn(List.of(expiredAttempt));
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 100)).thenReturn(true);
        when(examAttemptRepository.countByExamIdAndStudentId(77, 20)).thenReturn(1L);

        ExamQuestionItemDto eqItem = new ExamQuestionItemDto(10, 101, "Q1", "MULTIPLE_CHOICE", "[\"A\",\"B\"]", BigDecimal.TEN, 1);
        ExamSetVariantDto variantDto = new ExamSetVariantDto();
        variantDto.setQuestions(List.of(eqItem));
        when(randomService.generateSingleSet(eq(randExam), eq(List.of(savedBp)), anyString(), anyLong()))
                .thenReturn(variantDto);
        when(randomService.shuffleOptions(eq("[\"A\",\"B\"]"), anyLong()))
                .thenReturn(new ExamRandomizationService.ShuffledOptionsResult("[\"B\",\"A\"]", List.of(1, 0)));
        when(examAttemptRepository.save(any(ExamAttempt.class))).thenAnswer(inv -> {
            ExamAttempt a = inv.getArgument(0);
            if (a.getId() == null) a.setId(501);
            return a;
        });

        ExamStartResponse startRand = richService.startExam(student, 77);
        assertEquals(501, startRand.getAttemptId());
        assertEquals("EXPIRED", expiredAttempt.getStatus());
        assertNotNull(startRand.getSetLabel());
        assertEquals("[\"B\",\"A\"]", startRand.getQuestions().get(0).getOptionsJson());

        // updateCorrectionPolicy branches: null guard, locked same-policy allowed, locked diff-policy conflict, unlocked update
        assertThrows(IllegalArgumentException.class, () -> richService.updateCorrectionPolicy(instructor, 77, null));
        randExam.setQuestionCorrectionPolicy(QuestionCorrectionPolicy.AWARD_FULL_MARKS);
        when(examAttemptRepository.countByExamId(77)).thenReturn(1L);
        QuestionCorrectionPolicyResponse lockedSame = richService.updateCorrectionPolicy(
                instructor, 77, new QuestionCorrectionPolicyRequest(QuestionCorrectionPolicy.AWARD_FULL_MARKS));
        assertTrue(lockedSame.getIsLocked());
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> richService.updateCorrectionPolicy(
                instructor, 77, new QuestionCorrectionPolicyRequest(QuestionCorrectionPolicy.DROP_AND_RESCALE)));

        when(examAttemptRepository.countByExamId(77)).thenReturn(0L);
        QuestionCorrectionPolicyResponse unlocked = richService.updateCorrectionPolicy(
                instructor, 77, new QuestionCorrectionPolicyRequest(QuestionCorrectionPolicy.DROP_AND_RESCALE));
        assertFalse(unlocked.getIsLocked());
        assertEquals(QuestionCorrectionPolicy.DROP_AND_RESCALE, unlocked.getPolicy());
        assertEquals(QuestionCorrectionPolicy.DROP_AND_RESCALE, richService.getCorrectionPolicyForCorrection(77));
    }
}

