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
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudentAiLearningServiceTest {

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private LectureRepository lectureRepository;

    @Mock
    private LectureMaterialRepository lectureMaterialRepository;

    @Mock
    private QuestionRepository questionRepository;

    @Mock
    private QuizAttemptAnswerRepository quizAttemptAnswerRepository;

    @Mock
    private ExamAttemptRepository examAttemptRepository;

    @Mock
    private AiLearningQueryRepository aiLearningQueryRepository;

    @Mock
    private LlmOrchestrationService llmOrchestrationService;

    @Mock
    private LessonRepository lessonRepository;

    @Mock
    private LectureNotesDocumentRepository notesDocumentRepository;

    @Mock
    private AiLectureSynthesisRepository synthesisRepository;

    @InjectMocks
    private StudentAiLearningService aiLearningService;

    private User student;
    private Course course;

    @BeforeEach
    void setUp() {
        student = new User();
        student.setId(10);
        student.setRole("student");

        course = new Course();
        course.setId(50);
        course.setTitle("Machine Learning Basics");
        course.setDescription("Introduction to ML algorithms and neural networks.");
    }

    @Test
    void testAskAssistant_EnrolledStudent_Success() {
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(10, 50)).thenReturn(true);
        when(aiLearningQueryRepository.save(any(AiLearningQuery.class))).thenAnswer(i -> {
            AiLearningQuery q = i.getArgument(0);
            q.setId(1);
            return q;
        });

        AiAskRequest request = new AiAskRequest(50, "What is gradient descent?", "GENERAL", null);
        AiAskResponse response = aiLearningService.askAssistant(student, request);

        assertNotNull(response);
        assertEquals(50, response.getCourseId());
        assertEquals("What is gradient descent?", response.getPrompt());
        assertNotNull(response.getResponse());
        verify(aiLearningQueryRepository).save(any(AiLearningQuery.class));
    }

    @Test
    void testAskAssistant_NotEnrolled_ThrowsAccessDenied() {
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(10, 50)).thenReturn(false);

        AiAskRequest request = new AiAskRequest(50, "What is overfitting?", "GENERAL", null);

        assertThrows(AccessDeniedException.class, () ->
                aiLearningService.askAssistant(student, request)
        );
    }

    @Test
    void testGenerateSummary_Success() {
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(10, 50)).thenReturn(true);
        when(aiLearningQueryRepository.save(any(AiLearningQuery.class))).thenAnswer(i -> i.getArgument(0));

        AiSummaryRequest req = new AiSummaryRequest(50, null, null);
        AiSummaryResponse res = aiLearningService.generateSummary(student, req);

        assertNotNull(res);
        assertEquals(50, res.getCourseId());
        assertNotNull(res.getSummary());
        assertFalse(res.getKeyTakeaways().isEmpty());
    }

    @Test
    void testGetQuestionExplanation_Success() {
        Question q = new Question();
        q.setId(100);
        q.setQuestionText("What does SGD stand for?");
        q.setCorrectAnswer("Stochastic Gradient Descent");
        q.setTopic("Optimization");

        when(questionRepository.findByIdWithDetails(100)).thenReturn(Optional.of(q));

        QuestionExplanationResponse res = aiLearningService.getQuestionExplanation(student, 100, null);

        assertNotNull(res);
        assertEquals(100, res.getQuestionId());
        assertEquals("Stochastic Gradient Descent", res.getCorrectAnswer());
        assertEquals("Optimization", res.getTopic());
    }

    @Test
    void testIdentifyWeakTopics_Success() {
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));

        Question q = new Question();
        q.setTopic("Backpropagation");

        QuizAttemptAnswer wrongAns = new QuizAttemptAnswer();
        wrongAns.setQuestion(q);
        wrongAns.setEvaluationStatus(EvaluationStatus.INCORRECT);
        wrongAns.setAwardedMarks(BigDecimal.ZERO);

        when(quizAttemptAnswerRepository.findStudentAnswersByCourse(10, 50)).thenReturn(List.of(wrongAns));

        WeakTopicsResponse res = aiLearningService.identifyWeakTopics(student, 50);

        assertNotNull(res);
        assertEquals(50, res.getCourseId());
        assertTrue(res.getWeakTopics().contains("Backpropagation"));
    }

    @Test
    void testRecommendLearningResources_Success() {
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(quizAttemptAnswerRepository.findStudentAnswersByCourse(10, 50)).thenReturn(List.of());

        Lecture lecture = new Lecture();
        lecture.setId(501);
        lecture.setTitle("Introduction to Cost Functions");
        lecture.setOrderIndex(1);

        when(lectureRepository.findByCourseIdOrderByOrderIndexAsc(50)).thenReturn(List.of(lecture));
        when(lectureMaterialRepository.findActiveMaterialsByCourseId(50)).thenReturn(List.of());

        ResourceRecommendationResponse res = aiLearningService.recommendLearningResources(student, 50);

        assertNotNull(res);
        assertEquals(50, res.getCourseId());
        assertFalse(res.getRecommendedLectures().isEmpty());
    }

    @Test
    void testRecommendLearningResources_StrictlyScopesMaterialsToCourseAndPreventsLeakage() {
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(quizAttemptAnswerRepository.findStudentAnswersByCourse(10, 50)).thenReturn(List.of());

        Lecture lecture = new Lecture();
        lecture.setId(501);
        lecture.setTitle("Introduction to Cost Functions");
        when(lectureRepository.findByCourseIdOrderByOrderIndexAsc(50)).thenReturn(List.of(lecture));

        LectureMaterial courseMat = new LectureMaterial(501, "Cost Function Cheatsheet", "http://files/mat1.pdf", "pdf", true);
        courseMat.setId(901);

        // Strictly return only course materials, NOT global materials
        when(lectureMaterialRepository.findActiveMaterialsByCourseId(50)).thenReturn(List.of(courseMat));

        ResourceRecommendationResponse res = aiLearningService.recommendLearningResources(student, 50);

        assertNotNull(res);
        assertEquals(50, res.getCourseId());
        assertEquals(1, res.getRecommendedMaterials().size());
        assertEquals(901, res.getRecommendedMaterials().get(0).getId());
        assertEquals("Cost Function Cheatsheet", res.getRecommendedMaterials().get(0).getTitle());

        // Verify that global findAllActiveMaterials is NEVER invoked
        verify(lectureMaterialRepository, never()).findAllActiveMaterials();
        verify(lectureMaterialRepository, times(1)).findActiveMaterialsByCourseId(50);
    }

    @Test
    void testAskAssistant_WithLessonTranscriptAndNotes_WiresToLlmService() {
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(10, 50)).thenReturn(true);

        Lesson lesson = new Lesson();
        lesson.setId(201);
        lesson.setTitle("Backpropagation Mechanics");
        lesson.setContent("00:03:00 - The chain rule computes error gradients backwards.");
        when(lessonRepository.findById(201)).thenReturn(Optional.of(lesson));

        LectureNotesDocument doc = new LectureNotesDocument();
        doc.setExtractedText("Chain rule: dL/dw = dL/dy * dy/dw");
        when(notesDocumentRepository.findByLessonIdOrderByCreatedAtDesc(201)).thenReturn(List.of(doc));

        when(llmOrchestrationService.generateAssistantResponse(anyString(), anyString(), anyString(), anyString()))
                .thenReturn("Dynamic AI reply explaining the chain rule in detail.");
        when(llmOrchestrationService.generateFollowUps(anyString(), anyString(), anyString()))
                .thenReturn(List.of("How to handle vanishing gradients?"));

        when(aiLearningQueryRepository.save(any(AiLearningQuery.class))).thenAnswer(i -> {
            AiLearningQuery q = i.getArgument(0);
            q.setId(77);
            return q;
        });

        AiAskRequest req = new AiAskRequest(50, "How does the chain rule apply?", "LESSON", 201);
        AiAskResponse response = aiLearningService.askAssistant(student, req);

        assertNotNull(response);
        assertEquals("Dynamic AI reply explaining the chain rule in detail.", response.getResponse());
        assertEquals("Backpropagation Mechanics", response.getContextTitle());
        assertEquals(List.of("How to handle vanishing gradients?"), response.getSuggestedFollowUps());

        verify(llmOrchestrationService).generateAssistantResponse(
                eq("How does the chain rule apply?"),
                eq("Machine Learning Basics"),
                eq("Backpropagation Mechanics"),
                contains("Transcript/Content: 00:03:00")
        );
    }

    @Test
    void testGenerateSummary_CrossCourseMaterialAccess_ThrowsAccessDenied() {
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(10, 50)).thenReturn(true);

        LectureMaterial foreignMaterial = new LectureMaterial(888, "Unrelated Course Material", "http://foreign.pdf", "pdf", true);
        foreignMaterial.setId(444);
        when(lectureMaterialRepository.findByIdAndDeletedAtIsNull(444)).thenReturn(Optional.of(foreignMaterial));
        when(lectureMaterialRepository.existsByIdAndCourseId(444, 50)).thenReturn(false);

        AiSummaryRequest req = new AiSummaryRequest(50, null, 444);

        assertThrows(AccessDeniedException.class, () ->
                aiLearningService.generateSummary(student, req)
        );
    }

    @Test
    void testGenerateSummary_PermittedMaterial_WiresToLlmService() {
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(10, 50)).thenReturn(true);

        LectureMaterial courseMaterial = new LectureMaterial(501, "Linear Regression Summary Slides", "http://files/slides.pdf", "pdf", true);
        courseMaterial.setId(101);
        when(lectureMaterialRepository.findByIdAndDeletedAtIsNull(101)).thenReturn(Optional.of(courseMaterial));
        when(lectureMaterialRepository.existsByIdAndCourseId(101, 50)).thenReturn(true);

        AiSummaryResponse mockResponse = new AiSummaryResponse(
                50, "MATERIAL", 101, "Linear Regression Summary Slides",
                "Dynamic executive summary from synthesis engine.",
                List.of("Takeaway 1", "Takeaway 2"),
                List.of("Review Topic 1")
        );
        when(llmOrchestrationService.generateContextualSummary(eq(50), eq("MATERIAL"), eq(101), eq("Linear Regression Summary Slides"), anyString()))
                .thenReturn(mockResponse);
        when(aiLearningQueryRepository.save(any(AiLearningQuery.class))).thenAnswer(i -> i.getArgument(0));

        AiSummaryRequest req = new AiSummaryRequest(50, null, 101);
        AiSummaryResponse res = aiLearningService.generateSummary(student, req);

        assertNotNull(res);
        assertEquals("Dynamic executive summary from synthesis engine.", res.getSummary());
        assertEquals(2, res.getKeyTakeaways().size());
        verify(llmOrchestrationService).generateContextualSummary(eq(50), eq("MATERIAL"), eq(101), eq("Linear Regression Summary Slides"), anyString());
    }
}
