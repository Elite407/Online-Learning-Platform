package com.olp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.olp.dto.AiQuestionDraftDto;
import com.olp.dto.AiQuestionReviewDecisionResponse;
import com.olp.dto.AiQuestionReviewRequest;
import com.olp.dto.AiQuestionSuggestionRequest;
import com.olp.dto.AiQuestionSuggestionResponse;
import com.olp.entity.Course;
import com.olp.entity.CourseModule;
import com.olp.entity.CourseSection;
import com.olp.entity.Lecture;
import com.olp.entity.LectureNotesDocument;
import com.olp.entity.Lesson;
import com.olp.entity.Question;
import com.olp.entity.QuestionType;
import com.olp.entity.Quiz;
import com.olp.entity.QuizQuestion;
import com.olp.entity.User;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.LectureNotesDocumentRepository;
import com.olp.repository.LectureRepository;
import com.olp.repository.LessonRepository;
import com.olp.repository.QuestionRepository;
import com.olp.repository.QuizQuestionRepository;
import com.olp.repository.QuizRepository;
import com.olp.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InstructorAiSuggestionServiceTest {

    @Mock private InstructorAiProvider aiProvider;
    @Mock private CourseRepository courseRepository;
    @Mock private CourseInstructorRepository courseInstructorRepository;
    @Mock private LessonRepository lessonRepository;
    @Mock private LectureRepository lectureRepository;
    @Mock private LectureNotesDocumentRepository notesDocumentRepository;
    @Mock private QuestionRepository questionRepository;
    @Mock private QuizRepository quizRepository;
    @Mock private QuizQuestionRepository quizQuestionRepository;
    @Mock private UserRepository userRepository;

    private InstructorAiSuggestionService service;
    private User instructor;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new InstructorAiSuggestionService(
                aiProvider,
                courseRepository,
                courseInstructorRepository,
                lessonRepository,
                lectureRepository,
                notesDocumentRepository,
                questionRepository,
                quizRepository,
                quizQuestionRepository,
                userRepository,
                new ObjectMapper()
        );

        instructor = new User();
        instructor.setId(10);
        instructor.setName("Dr. Turing");
        instructor.setEmail("turing@olp.edu");
        instructor.setRole("instructor");
        instructor.setAccountStatus("active");

        course = new Course();
        course.setId(101);
        course.setTitle("Algorithms 101");
        course.setInstructor(instructor);
    }

    @Test
    void suggestQuestionsReturnsUnsavedDraftsAndDoesNotPersistAnything() {
        CourseModule mod = new CourseModule();
        mod.setCourse(course);
        CourseSection sec = new CourseSection();
        sec.setModule(mod);
        Lesson lesson = new Lesson();
        lesson.setId(55);
        lesson.setTitle("Binary Search");
        lesson.setContent("Divide sorted arrays in half.");
        lesson.setSection(sec);

        LectureNotesDocument doc = new LectureNotesDocument();
        doc.setLessonId(55);
        doc.setExtractedText("Worst-case time complexity is O(log n).");

        when(courseRepository.findById(101)).thenReturn(Optional.of(course));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(101, 10)).thenReturn(false);
        when(lessonRepository.findById(55)).thenReturn(Optional.of(lesson));
        when(notesDocumentRepository.findByLessonIdOrderByCreatedAtDesc(55)).thenReturn(List.of(doc));

        AiQuestionDraftDto d1 = new AiQuestionDraftDto();
        d1.setQuestionText("What is the worst-case time complexity of binary search?");
        d1.setQuestionType("MULTIPLE_CHOICE");
        d1.setOptions(List.of("O(log n)", "O(n)", "O(n^2)", "O(1)"));
        d1.setCorrectAnswer("O(log n)");
        d1.setExplanation("Each comparison halves the search space.");

        AiQuestionDraftDto d2 = new AiQuestionDraftDto();
        d2.setQuestionText("Explain why sorting is a precondition for binary search.");
        d2.setQuestionType("DESCRIPTIVE");
        d2.setGradingRubric("Mentions monotonicity and eliminating half the space.");

        when(aiProvider.suggestQuizQuestions(any())).thenReturn(
                new InstructorAiProvider.QuestionSuggestionResult(List.of(d1, d2), "GEMINI_RAG", false, null)
        );

        AiQuestionSuggestionRequest req = new AiQuestionSuggestionRequest();
        req.setLessonId(55);
        req.setCount(2);
        req.setQuestionTypes(List.of("MULTIPLE_CHOICE", "DESCRIPTIVE"));
        req.setDifficulty("MEDIUM");

        AiQuestionSuggestionResponse resp = service.suggestQuestions(instructor, 101, req);

        assertEquals(2, resp.getDrafts().size());
        assertEquals("AI-generated", resp.getLabel());
        assertFalse(resp.isDegraded());
        for (AiQuestionDraftDto draft : resp.getDrafts()) {
            assertNotNull(draft.getDraftId());
            assertEquals("AI_GENERATED", draft.getOrigin());
            assertEquals("DRAFT", draft.getReviewStatus());
            assertNull(draft.getSavedQuestionId());
        }

        // FR-I53 / FR-I55 invariant: NEVER write to questions or quiz_questions during generation
        verifyNoInteractions(questionRepository, quizQuestionRepository);
    }

    @Test
    void reviewDraftEditRejectAndAcceptToQuestionBankAndQuizEnforceOriginAndGate() {
        Lecture lecture = new Lecture();
        lecture.setId(77);
        lecture.setCourse(course);
        lecture.setTitle("Graph Traversal");
        lecture.setVideoId("abc123xyz");

        when(courseRepository.findById(101)).thenReturn(Optional.of(course));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(101, 10)).thenReturn(false);
        when(lectureRepository.findById(77)).thenReturn(Optional.of(lecture));

        AiQuestionDraftDto draft1 = new AiQuestionDraftDto();
        draft1.setQuestionText("BFS uses a queue.");
        draft1.setQuestionType("TRUE_FALSE");
        draft1.setOptions(List.of("True", "False"));
        draft1.setCorrectAnswer("True");

        AiQuestionDraftDto draft2 = new AiQuestionDraftDto();
        draft2.setQuestionText("Compute BFS edges on a tree of 10 nodes.");
        draft2.setQuestionType("NUMERICAL");
        draft2.setCorrectAnswer("9");
        draft2.setNumericalTolerance(new BigDecimal("0.01"));

        AiQuestionDraftDto draft3 = new AiQuestionDraftDto();
        draft3.setQuestionText("Draft to reject.");
        draft3.setQuestionType("MULTIPLE_CHOICE");
        draft3.setOptions(List.of("A", "B"));
        draft3.setCorrectAnswer("A");

        when(aiProvider.suggestQuizQuestions(any())).thenReturn(
                new InstructorAiProvider.QuestionSuggestionResult(List.of(draft1, draft2, draft3), "GEMINI_RAG", false, null)
        );

        AiQuestionSuggestionRequest req = new AiQuestionSuggestionRequest();
        req.setLectureId(77);
        req.setCount(3);
        req.setQuestionTypes(List.of("TRUE_FALSE", "NUMERICAL", "MULTIPLE_CHOICE"));

        AiQuestionSuggestionResponse suggested = service.suggestQuestions(instructor, 101, req);
        String id1 = suggested.getDrafts().get(0).getDraftId();
        String id2 = suggested.getDrafts().get(1).getDraftId();
        String id3 = suggested.getDrafts().get(2).getDraftId();

        // 1. EDIT does not persist
        AiQuestionReviewRequest editReq = new AiQuestionReviewRequest();
        editReq.setDecision("EDIT");
        editReq.setQuestionText("Breadth-First Search (BFS) uses a FIFO queue.");
        AiQuestionReviewDecisionResponse edited = service.reviewDraft(instructor, id1, editReq);
        assertEquals("DRAFT", edited.getReviewStatus());
        assertFalse(edited.isPersisted());
        assertEquals("Breadth-First Search (BFS) uses a FIFO queue.", edited.getDraft().getQuestionText());
        verify(questionRepository, never()).save(any());

        // 2. REJECT does not persist
        AiQuestionReviewRequest rejectReq = new AiQuestionReviewRequest();
        rejectReq.setDecision("REJECT");
        AiQuestionReviewDecisionResponse rejected = service.reviewDraft(instructor, id3, rejectReq);
        assertEquals("REJECTED", rejected.getReviewStatus());
        assertFalse(rejected.isPersisted());
        verify(questionRepository, never()).save(any());

        // 3. ACCEPT into QUESTION_BANK sets origin = AI_GENERATED and isBankQuestion = true
        when(questionRepository.save(any(Question.class))).thenAnswer(inv -> {
            Question q = inv.getArgument(0);
            q.setId(901);
            return q;
        });

        AiQuestionReviewRequest bankAccept = new AiQuestionReviewRequest();
        bankAccept.setDecision("ACCEPT");
        bankAccept.setTargetType("QUESTION_BANK");
        AiQuestionReviewDecisionResponse bankResp = service.reviewDraft(instructor, id1, bankAccept);

        assertEquals("ACCEPTED", bankResp.getReviewStatus());
        assertTrue(bankResp.isPersisted());
        assertEquals(901, bankResp.getQuestionId());
        assertEquals("AI_GENERATED", bankResp.getOrigin());
        assertEquals(Boolean.TRUE, bankResp.getIsBankQuestion());

        ArgumentCaptor<Question> qCaptor = ArgumentCaptor.forClass(Question.class);
        verify(questionRepository).save(qCaptor.capture());
        assertEquals("AI_GENERATED", qCaptor.getValue().getOrigin());
        assertEquals(Boolean.TRUE, qCaptor.getValue().getIsBankQuestion());

        // 4. ACCEPT into QUIZ saves Question (origin=AI_GENERATED, isBankQuestion=false) + QuizQuestion
        Quiz quiz = new Quiz();
        quiz.setId(300);
        quiz.setCourse(course);
        when(quizRepository.findById(300)).thenReturn(Optional.of(quiz));
        when(quizQuestionRepository.findMaxOrderIndexByQuizId(300)).thenReturn(4);
        when(questionRepository.save(any(Question.class))).thenAnswer(inv -> {
            Question q = inv.getArgument(0);
            q.setId(902);
            return q;
        });
        when(quizQuestionRepository.save(any(QuizQuestion.class))).thenAnswer(inv -> {
            QuizQuestion qq = inv.getArgument(0);
            qq.setId(401);
            return qq;
        });

        AiQuestionReviewRequest quizAccept = new AiQuestionReviewRequest();
        quizAccept.setDecision("ACCEPT");
        quizAccept.setTargetType("QUIZ");
        quizAccept.setQuizId(300);
        AiQuestionReviewDecisionResponse quizResp = service.reviewDraft(instructor, id2, quizAccept);

        assertEquals("ACCEPTED", quizResp.getReviewStatus());
        assertTrue(quizResp.isPersisted());
        assertEquals(902, quizResp.getQuestionId());
        assertEquals(300, quizResp.getQuizId());
        assertEquals(401, quizResp.getQuizQuestionId());
        assertEquals("AI_GENERATED", quizResp.getOrigin());
        assertEquals(Boolean.FALSE, quizResp.getIsBankQuestion());

        ArgumentCaptor<QuizQuestion> qqCaptor = ArgumentCaptor.forClass(QuizQuestion.class);
        verify(quizQuestionRepository).save(qqCaptor.capture());
        assertEquals(5, qqCaptor.getValue().getOrderIndex());
        assertEquals(QuestionType.NUMERICAL, qqCaptor.getValue().getQuestion().getQuestionType());
    }

    @Test
    void flaskClientClampsTimeoutsToFiveSecondsAndDegradesGracefullyOnTimeout() {
        FlaskInstructorAiClient configured = new FlaskInstructorAiClient(new ObjectMapper(), "http://localhost:8000", 9000, 12000);
        assertTrue(configured.getConnectTimeoutMs() <= 5000);
        assertTrue(configured.getReadTimeoutMs() <= 5000);

        RestTemplate mockRest = mock(RestTemplate.class);
        when(mockRest.postForEntity(anyString(), any(), eq(String.class)))
                .thenThrow(new ResourceAccessException("Read timed out"));

        FlaskInstructorAiClient client = new FlaskInstructorAiClient(mockRest, new ObjectMapper(), "http://localhost:8000");
        InstructorAiProvider.QuestionSuggestionResult result = client.suggestQuizQuestions(
                new InstructorAiProvider.QuestionSuggestionCommand(
                        "Sample lecture notes", null, "Hashing", 3,
                        List.of("MULTIPLE_CHOICE", "NUMERICAL", "DESCRIPTIVE"), "HARD"
                )
        );

        assertTrue(result.degraded());
        assertNotNull(result.notice());
        assertEquals(3, result.drafts().size());
        assertEquals("AI_GENERATED", result.drafts().get(0).getOrigin());
        assertEquals("DRAFT", result.drafts().get(0).getReviewStatus());
    }
}
