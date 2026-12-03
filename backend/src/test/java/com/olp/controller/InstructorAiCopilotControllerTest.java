package com.olp.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.olp.dto.AiPerformanceSummaryResponse;
import com.olp.dto.AiPerformanceSummaryReviewRequest;
import com.olp.dto.AiQuestionDraftDto;
import com.olp.dto.AiQuestionReviewDecisionResponse;
import com.olp.dto.AiQuestionReviewRequest;
import com.olp.dto.AiQuestionSuggestionRequest;
import com.olp.dto.AiQuestionSuggestionResponse;
import com.olp.dto.AiSynthesisPublishRequest;
import com.olp.dto.AiSynthesisResponse;
import com.olp.entity.AiLectureSynthesis;
import com.olp.entity.Course;
import com.olp.entity.CourseModule;
import com.olp.entity.CourseSection;
import com.olp.entity.Lesson;
import com.olp.entity.Question;
import com.olp.entity.User;
import com.olp.repository.AiLectureSynthesisRepository;
import com.olp.repository.LectureNotesDocumentRepository;
import com.olp.repository.LessonRepository;
import com.olp.repository.QuestionRepository;
import com.olp.repository.UserRepository;
import com.olp.service.InstructorAiSuggestionService;
import com.olp.service.InstructorAnalyticsSummaryService;
import com.olp.service.LectureDocumentTextExtractor;
import com.olp.service.LlmOrchestrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InstructorAiCopilotControllerTest {

    @Mock private InstructorAiSuggestionService suggestionService;
    @Mock private InstructorAnalyticsSummaryService analyticsSummaryService;
    @Mock private Authentication authentication;

    private InstructorAiCopilotController controller;
    private User instructor;

    @BeforeEach
    void setUp() {
        controller = new InstructorAiCopilotController(suggestionService, analyticsSummaryService);
        instructor = new User();
        instructor.setId(7);
        instructor.setRole("instructor");
        instructor.setAccountStatus("active");
    }

    @Test
    void copilotEndpointsDelegateCleanlyToServices() {
        when(suggestionService.resolveUser(authentication)).thenReturn(instructor);
        when(analyticsSummaryService.resolveUser(authentication)).thenReturn(instructor);

        AiQuestionSuggestionResponse suggestionResp = new AiQuestionSuggestionResponse();
        suggestionResp.setCourseId(101);
        suggestionResp.setLabel("AI-generated");
        when(suggestionService.suggestQuestions(eq(instructor), eq(101), any())).thenReturn(suggestionResp);

        ResponseEntity<AiQuestionSuggestionResponse> r1 = controller.suggestQuizQuestions(
                101, new AiQuestionSuggestionRequest(), authentication);
        assertEquals(HttpStatus.OK, r1.getStatusCode());
        assertEquals("AI-generated", r1.getBody().getLabel());

        AiQuestionDraftDto draft = new AiQuestionDraftDto();
        draft.setDraftId("draft-1");
        draft.setOrigin("AI_GENERATED");
        when(suggestionService.getDraft(instructor, "draft-1")).thenReturn(draft);

        ResponseEntity<AiQuestionDraftDto> r2 = controller.getQuestionDraft("draft-1", authentication);
        assertEquals(HttpStatus.OK, r2.getStatusCode());
        assertEquals("draft-1", r2.getBody().getDraftId());

        AiQuestionReviewDecisionResponse decisionResp = new AiQuestionReviewDecisionResponse();
        decisionResp.setDraftId("draft-1");
        decisionResp.setReviewStatus("ACCEPTED");
        decisionResp.setPersisted(true);
        decisionResp.setOrigin("AI_GENERATED");
        when(suggestionService.reviewDraft(eq(instructor), eq("draft-1"), any())).thenReturn(decisionResp);

        ResponseEntity<AiQuestionReviewDecisionResponse> r3 = controller.reviewQuestionDraft(
                "draft-1", new AiQuestionReviewRequest(), authentication);
        assertEquals(HttpStatus.OK, r3.getStatusCode());
        assertTrue(r3.getBody().isPersisted());

        AiPerformanceSummaryResponse summaryResp = new AiPerformanceSummaryResponse();
        summaryResp.setSummaryId("sum-1");
        summaryResp.setLabel("AI-generated");
        when(analyticsSummaryService.getPerformanceTrendSummary(instructor, 101, true, "ALL", false))
                .thenReturn(summaryResp);

        ResponseEntity<AiPerformanceSummaryResponse> r4 = controller.getPerformanceSummary(
                101, true, "ALL", false, authentication);
        assertEquals(HttpStatus.OK, r4.getStatusCode());
        assertEquals("AI-generated", r4.getBody().getLabel());

        summaryResp.setReviewStatus("ACCEPTED");
        when(analyticsSummaryService.reviewPerformanceSummary(eq(instructor), eq("sum-1"), any()))
                .thenReturn(summaryResp);

        ResponseEntity<AiPerformanceSummaryResponse> r5 = controller.reviewPerformanceSummary(
                "sum-1", new AiPerformanceSummaryReviewRequest(), authentication);
        assertEquals(HttpStatus.OK, r5.getStatusCode());
        assertEquals("ACCEPTED", r5.getBody().getReviewStatus());
    }

    @Test
    void synthesisExportToQuestionBankSetsAiGeneratedOriginAndBankFlag() throws Exception {
        LlmOrchestrationService orchestrationService = mock(LlmOrchestrationService.class);
        LectureDocumentTextExtractor extractor = mock(LectureDocumentTextExtractor.class);
        LectureNotesDocumentRepository notesRepo = mock(LectureNotesDocumentRepository.class);
        AiLectureSynthesisRepository synthRepo = mock(AiLectureSynthesisRepository.class);
        LessonRepository lessonRepo = mock(LessonRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        QuestionRepository questionRepo = mock(QuestionRepository.class);

        AiLectureSynthesisController synthesisController = new AiLectureSynthesisController(
                orchestrationService, extractor, notesRepo, synthRepo, lessonRepo, userRepo, questionRepo, new ObjectMapper()
        );

        Course course = new Course();
        course.setId(101);
        CourseModule mod = new CourseModule();
        mod.setCourse(course);
        CourseSection sec = new CourseSection();
        sec.setModule(mod);
        Lesson lesson = new Lesson();
        lesson.setId(44);
        lesson.setTitle("Caching");
        lesson.setSection(sec);

        AiLectureSynthesis synthesis = new AiLectureSynthesis();
        synthesis.setId(88);
        synthesis.setLessonId(44);
        synthesis.setInstructorId(7);
        synthesis.setQuizQuestionsJson(
                "[{\"questionText\":\"What is cache eviction?\",\"questionType\":\"MULTIPLE_CHOICE\","
                        + "\"options\":[\"Removing stale entries\",\"Adding entries\"],"
                        + "\"correctAnswers\":[\"Removing stale entries\"],"
                        + "\"explanation\":\"Frees space.\",\"bloomLevel\":\"UNDERSTAND\"}]"
        );

        when(authentication.getPrincipal()).thenReturn(instructor);
        when(synthRepo.findById(88)).thenReturn(Optional.of(synthesis));
        when(synthRepo.save(any(AiLectureSynthesis.class))).thenAnswer(inv -> inv.getArgument(0));
        when(lessonRepo.findById(44)).thenReturn(Optional.of(lesson));
        when(orchestrationService.mapToResponse(any(), any())).thenReturn(mock(AiSynthesisResponse.class));

        AiSynthesisPublishRequest req = new AiSynthesisPublishRequest();
        req.setExportQuestionsToQuestionBank(true);
        req.setTargetTopicTag("Caching");

        synthesisController.publishSynthesis(88, req, authentication);

        ArgumentCaptor<Question> captor = ArgumentCaptor.forClass(Question.class);
        verify(questionRepo, times(1)).save(captor.capture());
        assertEquals("AI_GENERATED", captor.getValue().getOrigin());
        assertEquals(Boolean.TRUE, captor.getValue().getIsBankQuestion());
    }
}
