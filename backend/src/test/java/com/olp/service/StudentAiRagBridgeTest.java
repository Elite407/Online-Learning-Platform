package com.olp.service;

import com.olp.controller.StudentAiAssistantController;
import com.olp.dto.RagAskResponse;
import com.olp.entity.*;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudentAiRagBridgeTest {

    @Mock private CourseRepository courseRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private LectureRepository lectureRepository;
    @Mock private LectureMaterialRepository lectureMaterialRepository;
    @Mock private QuestionRepository questionRepository;
    @Mock private QuizAttemptAnswerRepository quizAttemptAnswerRepository;
    @Mock private ExamAttemptRepository examAttemptRepository;
    @Mock private AiLearningQueryRepository aiLearningQueryRepository;
    @Mock private LlmOrchestrationService llmOrchestrationService;
    @Mock private LessonRepository lessonRepository;
    @Mock private LectureNotesDocumentRepository notesDocumentRepository;
    @Mock private AiLectureSynthesisRepository synthesisRepository;

    @InjectMocks
    private StudentAiLearningService aiLearningService;

    private User student;
    private Course course;
    private Lecture lecture;

    @BeforeEach
    void setUp() {
        student = new User();
        student.setId(10);
        student.setRole("student");

        course = new Course();
        course.setId(50);
        course.setTitle("Python Programming");

        lecture = new Lecture(course, "Python for Beginners", "https://www.youtube.com/watch?v=kqtD5dpn9C8", "kqtD5dpn9C8", 1);
        lecture.setId(7);
    }

    @Test
    void testAskAssistantWithPdf_ResolvesLectureVideoIdAndForwardsToRag() {
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(10, 50)).thenReturn(true);
        when(lectureRepository.findByIdAndCourseId(7, 50)).thenReturn(Optional.of(lecture));

        RagAskResponse mockRag = new RagAskResponse();
        mockRag.setQuestion("How do variables work?");
        mockRag.setAnswer("Variables store values [Python for Beginners @ 08:47].");
        mockRag.setMode("GEMINI_RAG");
        mockRag.setCitations(List.of(new RagAskResponse.CitationDto("Python for Beginners", "08:47", 527, "variables...")));

        when(llmOrchestrationService.askWithPdfRag(
                eq("How do variables work?"), any(), eq("notes.pdf"),
                eq("kqtD5dpn9C8"), eq("Python for Beginners"), eq("Python Programming"), isNull()
        )).thenReturn(mockRag);
        when(llmOrchestrationService.generateFollowUps(any(), any(), any())).thenReturn(List.of("Try an exercise"));
        when(aiLearningQueryRepository.save(any(AiLearningQuery.class))).thenAnswer(inv -> {
            AiLearningQuery q = inv.getArgument(0);
            q.setId(99);
            return q;
        });

        MockMultipartFile pdfFile = new MockMultipartFile("file", "notes.pdf", "application/pdf", "dummy pdf".getBytes());
        RagAskResponse result = aiLearningService.askAssistantWithPdf(student, 50, "How do variables work?", 7, null, pdfFile);

        assertNotNull(result);
        assertEquals(99, result.getQueryId());
        assertEquals(50, result.getCourseId());
        assertEquals("GEMINI_RAG", result.getMode());
        assertEquals(1, result.getCitations().size());
        assertEquals("08:47", result.getCitations().get(0).getTimestamp());
        verify(aiLearningQueryRepository).save(any(AiLearningQuery.class));
    }

    @Test
    void testAskAssistantWithPdf_NotEnrolled_ThrowsAccessDenied() {
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(10, 50)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () ->
                aiLearningService.askAssistantWithPdf(student, 50, "Explain variables", 7, null, null));
    }

    @Test
    void testController_AskAssistantWithPdf_Returns200() {
        StudentAiLearningService mockService = mock(StudentAiLearningService.class);
        StudentAiAssistantController controller = new StudentAiAssistantController(mockService);
        Authentication auth = new UsernamePasswordAuthenticationToken(student, null);

        RagAskResponse expected = new RagAskResponse();
        expected.setMode("GEMINI_RAG");
        when(mockService.askAssistantWithPdf(student, 50, "Explain?", 7, null, null)).thenReturn(expected);

        ResponseEntity<RagAskResponse> response = controller.askAssistantWithPdf(50, "Explain?", 7, null, null, auth);

        assertEquals(200, response.getStatusCode().value());
        assertEquals("GEMINI_RAG", response.getBody().getMode());
    }
}