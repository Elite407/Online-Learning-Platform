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
import org.springframework.mock.web.MockMultipartFile;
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

    @Test
    void testWeakTopicsRecommendationsAndAskWithPdf_CoversAllBranchesAndBoundaries() {
        // 1. identifyWeakTopics: STRONG (>=80%), MODERATE (60-79%), WEAK (<60%) + default "General"
        Course courseWithTitle = new Course();
        courseWithTitle.setId(50);
        courseWithTitle.setTitle("Algorithms");
        when(courseRepository.findById(50)).thenReturn(Optional.of(courseWithTitle));

        Question qStrong = new Question(); qStrong.setId(1); qStrong.setTopic("Trees");
        Question qMod1 = new Question(); qMod1.setId(2); qMod1.setTopic("DP");
        Question qMod2 = new Question(); qMod2.setId(3); qMod2.setTopic("DP");
        Question qWeak = new Question(); qWeak.setId(4); qWeak.setTopic("Graphs"); qWeak.setQuestionText("Explain BFS");
        Question qBlankTopic = new Question(); qBlankTopic.setId(5); qBlankTopic.setTopic(" ");

        List<QuizAttemptAnswer> answers = List.of(
                new QuizAttemptAnswer(null, qStrong, "A", BigDecimal.ONE, BigDecimal.ONE, EvaluationStatus.CORRECT, null, null),
                new QuizAttemptAnswer(null, qMod1, "A", BigDecimal.ONE, BigDecimal.ONE, EvaluationStatus.CORRECT, null, null),
                new QuizAttemptAnswer(null, qMod2, "B", BigDecimal.ONE, BigDecimal.TEN, EvaluationStatus.CORRECT, null, null),
                // Add 2 more MOD so DP is 3/5 = 60% (exact MODERATE boundary!)
                new QuizAttemptAnswer(null, qMod1, "A", BigDecimal.ONE, BigDecimal.ONE, EvaluationStatus.CORRECT, null, null),
                new QuizAttemptAnswer(null, qMod2, "X", BigDecimal.ZERO, BigDecimal.ONE, EvaluationStatus.INCORRECT, null, null),
                new QuizAttemptAnswer(null, qMod2, "X", BigDecimal.ZERO, BigDecimal.ONE, EvaluationStatus.INCORRECT, null, null),
                // Graphs 0/1 = 0% (WEAK)
                new QuizAttemptAnswer(null, qWeak, "X", BigDecimal.ZERO, BigDecimal.ONE, EvaluationStatus.INCORRECT, null, null),
                // Blank topic -> "General" 1/1 = 100% (STRONG)
                new QuizAttemptAnswer(null, qBlankTopic, "Y", new BigDecimal("0.5"), BigDecimal.ONE, EvaluationStatus.PARTIALLY_CORRECT, null, null)
        );
        when(quizAttemptAnswerRepository.findStudentAnswersByCourse(10, 50)).thenReturn(answers);

        WeakTopicsResponse weak = aiLearningService.identifyWeakTopics(student, 50);
        assertEquals(8, weak.getTotalQuestionsEvaluated());
        assertEquals(List.of("Graphs"), weak.getWeakTopics());
        assertTrue(weak.getFeedbackSummary().contains("Graphs"));
        assertTrue(weak.getTopicBreakdown().stream().anyMatch(t -> "Trees".equals(t.getTopic()) && "STRONG".equals(t.getStatus())));
        assertTrue(weak.getTopicBreakdown().stream().anyMatch(t -> "DP".equals(t.getTopic()) && "MODERATE".equals(t.getStatus())));
        assertTrue(weak.getTopicBreakdown().stream().anyMatch(t -> "General".equals(t.getTopic()) && "STRONG".equals(t.getStatus())));

        // 2. recommendLearningResources matching + fallback material fill + practice question
        Lecture matchingLec = new Lecture(courseWithTitle, "Graphs & Shortest Paths", "https://youtu.be/abc12345678", 1);
        matchingLec.setId(11);
        LectureMaterial mat1 = new LectureMaterial(11, "Graphs Notes", "/files/g.pdf", "pdf", true);
        mat1.setId(21);
        LectureMaterial mat2 = new LectureMaterial(11, "General Review", "/files/r.pdf", "pdf", true);
        mat2.setId(22);

        when(lectureRepository.findByCourseIdOrderByOrderIndexAsc(50)).thenReturn(List.of(matchingLec));
        when(lectureMaterialRepository.findActiveMaterialsByCourseId(50)).thenReturn(List.of(mat1, mat2));
        when(questionRepository.findByCourseIdAndTopicAndDifficulty(50, "Graphs", null)).thenReturn(List.of(qWeak));

        ResourceRecommendationResponse rec = aiLearningService.recommendLearningResources(student, 50);
        assertEquals(1, rec.getRecommendedLectures().size());
        assertEquals(2, rec.getRecommendedMaterials().size());
        assertEquals(1, rec.getRecommendedPracticeQuestions().size());
        assertEquals("MEDIUM", rec.getRecommendedPracticeQuestions().get(0).getDifficulty());

        // 3. askAssistantWithPdf: validation, lecture YouTube ID extraction, lesson path, and fallback
        assertThrows(IllegalArgumentException.class,
                () -> aiLearningService.askAssistantWithPdf(student, 50, " ", null, null, null));
        when(enrollmentRepository.existsByStudentIdAndCourseId(10, 50)).thenReturn(false);
        assertThrows(AccessDeniedException.class,
                () -> aiLearningService.askAssistantWithPdf(student, 50, "Explain?", null, null, null));

        when(enrollmentRepository.existsByStudentIdAndCourseId(10, 50)).thenReturn(true);
        when(lectureRepository.findByIdAndCourseId(11, 50)).thenReturn(Optional.of(matchingLec));
        RagAskResponse mockRag = new RagAskResponse();
        mockRag.setAnswer("BFS uses a queue");
        mockRag.setMode("GEMINI_RAG");
        when(llmOrchestrationService.askWithPdfRag(
                eq("What is BFS?"), any(byte[].class), eq("slides.pdf"), eq("abc12345678"),
                eq("Graphs & Shortest Paths"), eq("Algorithms"), isNull())).thenReturn(mockRag);
        when(llmOrchestrationService.generateFollowUps(anyString(), anyString(), any()))
                .thenReturn(List.of("Follow-up 1"));
        when(aiLearningQueryRepository.save(any(AiLearningQuery.class))).thenAnswer(inv -> {
            AiLearningQuery q = inv.getArgument(0);
            q.setId(901);
            return q;
        });

        MockMultipartFile pdf = new MockMultipartFile("file", "slides.pdf", "application/pdf", "pdf".getBytes());
        RagAskResponse ragOut = aiLearningService.askAssistantWithPdf(student, 50, "What is BFS?", 11, null, pdf);
        assertEquals(901, ragOut.getQueryId());
        assertEquals(50, ragOut.getCourseId());
        assertEquals(List.of("Follow-up 1"), ragOut.getSuggestedFollowUps());

        // Lesson context path with watch?v= ID extraction
        Lesson lesson = new Lesson();
        lesson.setId(77);
        lesson.setTitle("DFS Lesson");
        lesson.setContent("DFS uses stack");
        lesson.setContentUrl("https://www.youtube.com/watch?v=xyz98765432");
        when(lessonRepository.findById(77)).thenReturn(Optional.of(lesson));
        when(llmOrchestrationService.askWithPdfRag(
                eq("Why stack?"), isNull(), isNull(), eq("xyz98765432"),
                eq("DFS Lesson"), eq("Algorithms"), eq("DFS uses stack"))).thenReturn(mockRag);

        assertEquals("BFS uses a queue",
                aiLearningService.askAssistantWithPdf(student, 50, "Why stack?", null, 77, null).getAnswer());
    }

    @Test
    void testFallbackConstructorNullValidationOwnershipGuardsAndContextVariants() throws Exception {
        // 8-arg constructor without LLM orchestration exercises deterministic fallback branches
        StudentAiLearningService noLlm = new StudentAiLearningService(
                courseRepository, enrollmentRepository, lectureRepository, lectureMaterialRepository,
                questionRepository, quizAttemptAnswerRepository, examAttemptRepository, aiLearningQueryRepository
        );

        assertThrows(com.olp.exception.InvalidCredentialsException.class, () -> noLlm.askAssistant(null, new AiAskRequest(50, "Q", null, null)));
        assertThrows(IllegalArgumentException.class, () -> noLlm.askAssistant(student, new AiAskRequest(null, "Q", null, null)));
        assertThrows(IllegalArgumentException.class, () -> noLlm.askAssistant(student, new AiAskRequest(50, " ", null, null)));
        assertThrows(com.olp.exception.InvalidCredentialsException.class, () -> noLlm.generateSummary(null, new AiSummaryRequest(50, null, null)));
        assertThrows(IllegalArgumentException.class, () -> noLlm.generateSummary(student, new AiSummaryRequest(null, null, null)));
        assertThrows(com.olp.exception.InvalidCredentialsException.class, () -> noLlm.getQuestionExplanation(null, 1, null));
        assertThrows(IllegalArgumentException.class, () -> noLlm.getQuestionExplanation(student, null, null));
        assertThrows(com.olp.exception.InvalidCredentialsException.class, () -> noLlm.identifyWeakTopics(null, 50));
        assertThrows(com.olp.exception.InvalidCredentialsException.class, () -> noLlm.recommendLearningResources(null, 50));
        assertThrows(com.olp.exception.InvalidCredentialsException.class, () -> noLlm.askAssistantWithPdf(null, 50, "Q", null, null, null));
        assertThrows(IllegalArgumentException.class, () -> noLlm.askAssistantWithPdf(student, null, "Q", null, null, null));

        when(courseRepository.findById(999)).thenReturn(Optional.empty());
        assertThrows(com.olp.exception.ResourceNotFoundException.class,
                () -> noLlm.askAssistant(student, new AiAskRequest(999, "Q", null, null)));

        course.setLearningOutcomes("Understand ML;Apply gradients");
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        User inst = new User("Inst", "i@olp.test", "h", "instructor");
        inst.setId(99);
        Lecture lec = new Lecture(course, "Gradient Lecture", "https://youtu.be/abc12345678", 1);
        lec.setId(12);
        LectureMaterial mat = new LectureMaterial(12, "Slides", "/s.pdf", "pdf", true);
        mat.setId(33);
        when(lectureRepository.findByIdAndCourseId(12, 50)).thenReturn(Optional.of(lec));
        when(lectureMaterialRepository.findByLectureIdAndDeletedAtIsNullOrderByOrderIndexAscIdAsc(12))
                .thenReturn(List.of(mat));
        when(lectureMaterialRepository.findByIdAndDeletedAtIsNull(33)).thenReturn(Optional.of(mat));
        when(lectureMaterialRepository.existsByIdAndCourseId(33, 50)).thenReturn(true);
        when(aiLearningQueryRepository.save(any(AiLearningQuery.class))).thenAnswer(inv -> {
            AiLearningQuery q = inv.getArgument(0);
            q.setId(555);
            return q;
        });

        // Instructor skips enrollment check + LECTURE/MATERIAL context + null LLM fallback
        AiAskResponse lecAsk = noLlm.askAssistant(inst, new AiAskRequest(50, "Explain", "LECTURE", 12));
        assertEquals("Gradient Lecture", lecAsk.getContextTitle());
        assertEquals(3, lecAsk.getSuggestedFollowUps().size());

        AiAskResponse matAsk = noLlm.askAssistant(inst, new AiAskRequest(50, "Summarize slide", "MATERIAL", 33));
        assertEquals("Slides", matAsk.getContextTitle());

        AiSummaryResponse lecSum = noLlm.generateSummary(inst, new AiSummaryRequest(50, 12, null));
        assertEquals("LECTURE", lecSum.getSourceType());
        assertTrue(lecSum.getSummary().contains("Gradient Lecture"));

        when(lectureRepository.findByIdAndCourseId(404, 50)).thenReturn(Optional.empty());
        assertThrows(com.olp.exception.ResourceNotFoundException.class,
                () -> noLlm.generateSummary(inst, new AiSummaryRequest(50, 404, null)));

        // Strong cohort feedback branch (totalQuestions > 0 and weakTopics empty)
        Question qTrees = new Question(); qTrees.setId(8); qTrees.setTopic("Trees");
        when(quizAttemptAnswerRepository.findStudentAnswersByCourse(10, 50)).thenReturn(List.of(
                new QuizAttemptAnswer(null, qTrees, "A", BigDecimal.ONE, BigDecimal.ONE, EvaluationStatus.CORRECT, null, null)
        ));
        WeakTopicsResponse strongRes = noLlm.identifyWeakTopics(student, 50);
        assertTrue(strongRes.getFeedbackSummary().contains("Great job!"));

        // Question explanation attempt ownership guard + null fallback fields
        Question openQ = new Question();
        openQ.setId(70);
        openQ.setQuestionText("Essay Q");
        when(questionRepository.findByIdWithDetails(70)).thenReturn(Optional.of(openQ));
        ExamAttempt foreignAttempt = new ExamAttempt();
        foreignAttempt.setStudent(inst);
        when(examAttemptRepository.findById(800)).thenReturn(Optional.of(foreignAttempt));
        assertThrows(AccessDeniedException.class, () -> noLlm.getQuestionExplanation(student, 70, 800));

        QuestionExplanationResponse openExp = noLlm.getQuestionExplanation(student, 70, null);
        assertEquals("MULTIPLE_CHOICE", openExp.getQuestionType());
        assertEquals("General", openExp.getTopic());
        assertEquals("See rubric", openExp.getCorrectAnswer());

        // askAssistantWithPdf fallback (first lecture resolved) + IOException handling on bad file
        when(lectureRepository.findByCourseIdOrderByOrderIndexAsc(50)).thenReturn(List.of(lec));
        RagAskResponse noLlmRag = noLlm.askAssistantWithPdf(inst, 50, "Explain?", null, null, null);
        assertEquals("DETERMINISTIC_FALLBACK", noLlmRag.getMode());
        assertEquals("Gradient Lecture", noLlmRag.getContextTitle());

        org.springframework.web.multipart.MultipartFile brokenFile = mock(org.springframework.web.multipart.MultipartFile.class);
        when(brokenFile.isEmpty()).thenReturn(false);
        when(brokenFile.getOriginalFilename()).thenReturn("bad.pdf");
        when(brokenFile.getBytes()).thenThrow(new java.io.IOException("corrupt"));
        assertThrows(IllegalArgumentException.class,
                () -> noLlm.askAssistantWithPdf(inst, 50, "Read?", null, null, brokenFile));
    }
}
