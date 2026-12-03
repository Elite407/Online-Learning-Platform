package com.olp.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olp.dto.AiSynthesisRequest;
import com.olp.dto.AiSynthesisResponse;
import com.olp.dto.RagAskResponse;
import com.olp.entity.AiLectureSynthesis;
import com.olp.entity.Lesson;
import com.olp.repository.AiLectureSynthesisRepository;
import com.olp.repository.LessonRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LlmOrchestrationServiceTest {

    @Mock
    private LectureContextPyramidService contextPyramidService;

    @Mock
    private AiLectureSynthesisRepository synthesisRepository;

    @Mock
    private LessonRepository lessonRepository;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private LlmOrchestrationService orchestrationService;

    private Lesson lesson;

    @BeforeEach
    void setUp() {
        lesson = new Lesson();
        lesson.setId(101);
        lesson.setTitle("Consensus State Machines");
    }

    @Test
    void testGenerateSynthesis_Success() {
        when(lessonRepository.findById(101)).thenReturn(Optional.of(lesson));

        Map<String, Object> pyramid = Map.of(
                "course", Map.of("title", "Distributed Systems"),
                "trajectory", Map.of("lesson_title", "Consensus State Machines", "lesson_index", 5, "total_lessons_in_course", 20),
                "transcript_text", "00:02:10 - Welcome to consensus state machines.",
                "extracted_notes_text", "- Invariants and safety guarantees."
        );
        when(contextPyramidService.assembleContextPyramid(any(), any(), any(), any(), any(), any()))
                .thenReturn(pyramid);

        when(synthesisRepository.save(any(AiLectureSynthesis.class))).thenAnswer(invocation -> {
            AiLectureSynthesis entity = invocation.getArgument(0);
            entity.setId(555);
            return entity;
        });

        AiSynthesisRequest req = new AiSynthesisRequest();
        req.setNotesDocumentId(202);
        req.setQuestionCount(3);

        AiSynthesisResponse response = orchestrationService.generateSynthesis(101, 77, req);

        assertNotNull(response);
        assertEquals(555, response.getId());
        assertEquals("Consensus State Machines", response.getLessonTitle());
        assertEquals("DRAFT", response.getReviewStatus());
        assertFalse(response.getPublishedToStudents());
        assertNotNull(response.getExecutiveSummary());
        assertNotNull(response.getFullStudyGuideMarkdown());
    }

    @Test
    void testGenerateAssistantResponse_WithGroundedSnippet_ReturnsStructuredReply() {
        String prompt = "What are the fault tolerance bounds for consensus?";
        String courseTitle = "Distributed Systems";
        String contextTitle = "Consensus State Machines";
        String contextSnippet = "Lesson: Consensus State Machines\nTranscript/Content: 00:05:00 - Quorum size requires floor(N/2) + 1 nodes.";

        String reply = orchestrationService.generateAssistantResponse(prompt, courseTitle, contextTitle, contextSnippet);

        assertNotNull(reply);
        assertTrue(reply.contains("Distributed Systems"));
        assertTrue(reply.contains("Consensus State Machines"));
        assertTrue(reply.contains("Quorum size requires floor(N/2) + 1 nodes"));
        assertTrue(reply.contains("Key Pedagogical Principles & Rules"));
    }

    @Test
    void testGenerateFollowUps_ReturnsContextualQuestions() {
        var followUps = orchestrationService.generateFollowUps("Explain 2PC", "Two-Phase Commit", "2PC ensures atomic commit");

        assertNotNull(followUps);
        assertEquals(3, followUps.size());
        assertTrue(followUps.get(0).contains("Two-Phase Commit"));
    }

    @Test
    void testGenerateContextualSummary_ReturnsPopulatedSummaryDto() {
        var summaryRes = orchestrationService.generateContextualSummary(
                42, "LECTURE", 101, "Paxos Protocol", "Paxos guarantees safety under asynchronous network partitions."
        );

        assertNotNull(summaryRes);
        assertEquals(42, summaryRes.getCourseId());
        assertEquals("LECTURE", summaryRes.getSourceType());
        assertEquals(101, summaryRes.getSourceId());
        assertEquals("Paxos Protocol", summaryRes.getSourceTitle());
        assertNotNull(summaryRes.getSummary());
        assertTrue(summaryRes.getSummary().contains("Paxos Protocol"));
        assertFalse(summaryRes.getKeyTakeaways().isEmpty());
        assertFalse(summaryRes.getSuggestedReviewTopics().isEmpty());
    }

    @Test
    void testHttpSynthesisMappingRagTaggingAndMistakeExplanation() throws Exception {
        RestTemplate restTemplate = org.mockito.Mockito.mock(RestTemplate.class);
        ReflectionTestUtils.setField(orchestrationService, "restTemplate", restTemplate);
        ReflectionTestUtils.setField(orchestrationService, "aiServiceUrl", "http://ai.local/synthesize");

        assertThrows(IllegalArgumentException.class,
                () -> orchestrationService.generateSynthesis(999, 1, new AiSynthesisRequest()));

        // HTTP 200 synthesis response populates all fields on persisted entity & mapped DTO
        String fullJson = """
                {
                  "executiveSummary": "HTTP Exec Summary",
                  "fullStudyGuideMarkdown": "# Full Guide",
                  "glossary": [{"term":"Quorum","formalDefinition":"Majority","intuition":"Over half","timestamp":"00:01"}],
                  "spokenNuances": [{"topic":"Edge","verbalInsight":"Careful","noteContext":"Slide 2","timestamp":"00:02"}],
                  "quizQuestions": [{"id":1,"questionText":"Q?","questionType":"MULTIPLE_CHOICE","options":["A"],"correctAnswers":["A"],"explanation":"Exp","timestamp":"00:03","bloomLevel":"Recall"}],
                  "flashcards": [{"id":1,"front":"F","back":"B","topic":"Consensus"}],
                  "modelProvider": "GEMINI_PRO",
                  "modelVersion": "v2",
                  "promptTokensUsed": 120,
                  "completionTokensUsed": 240,
                  "executionTimeMs": 333
                }
                """;
        when(lessonRepository.findById(101)).thenReturn(Optional.of(lesson));
        when(contextPyramidService.assembleContextPyramid(any(), any(), any(), any(), any(), any()))
                .thenReturn(Map.of("course", Map.of("title", "DS"), "trajectory", Map.of("lesson_title", "Paxos")));
        when(restTemplate.postForEntity(eq("http://ai.local/synthesize"), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok(fullJson));
        when(synthesisRepository.save(any(AiLectureSynthesis.class))).thenAnswer(inv -> {
            AiLectureSynthesis s = inv.getArgument(0);
            s.setId(88);
            s.setInstructorNotes("Approved notes");
            s.setReviewedAt(LocalDateTime.of(2026, 11, 20, 10, 0));
            s.setPublishedAt(LocalDateTime.of(2026, 11, 20, 11, 0));
            return s;
        });

        AiSynthesisResponse httpResp = orchestrationService.generateSynthesis(101, 77, new AiSynthesisRequest());
        assertEquals(88, httpResp.getId());
        assertEquals(101, httpResp.getLessonId());
        assertEquals(77, httpResp.getInstructorId());
        assertEquals("GEMINI_PRO", httpResp.getModelProvider());
        assertEquals("v2", httpResp.getModelVersion());
        assertEquals(120, httpResp.getPromptTokensUsed());
        assertEquals(240, httpResp.getCompletionTokensUsed());
        assertEquals(333, httpResp.getExecutionTimeMs());
        assertEquals("HTTP Exec Summary", httpResp.getExecutiveSummary());
        assertEquals("# Full Guide", httpResp.getFullStudyGuideMarkdown());
        assertEquals("Approved notes", httpResp.getInstructorNotes());
        assertNotNull(httpResp.getReviewedAt());
        assertNotNull(httpResp.getPublishedAt());
        assertEquals(1, httpResp.getGlossary().size());
        assertEquals(1, httpResp.getSpokenNuances().size());
        assertEquals(1, httpResp.getQuizQuestions().size());
        assertEquals(1, httpResp.getFlashcards().size());

        // askWithPdfRag HTTP 200 + citations + fallback
        JsonNode ragJson = objectMapper.readTree("""
                {
                  "answer": "RAG answer",
                  "pdfCharactersExtracted": 4200,
                  "mode": "GEMINI_RAG",
                  "citations": [{"lectureTitle":"Paxos","timestamp":"01:15","startSeconds":75,"excerpt":"Majority wins"}]
                }
                """);
        when(restTemplate.postForEntity(eq("http://ai.local/assistant/ask-with-pdf"), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(ragJson));

        RagAskResponse ragResp = orchestrationService.askWithPdfRag(
                "Explain quorum", "pdf-bytes".getBytes(), "notes.pdf", "vid-1", "Paxos", "DS", "Quorum excerpt");
        assertEquals("Explain quorum", ragResp.getQuestion());
        assertEquals("RAG answer", ragResp.getAnswer());
        assertEquals(4200, ragResp.getPdfCharactersExtracted());
        assertEquals("GEMINI_RAG", ragResp.getMode());
        assertEquals(1, ragResp.getCitations().size());
        assertEquals(75, ragResp.getCitations().get(0).getStartSeconds());

        when(restTemplate.postForEntity(eq("http://ai.local/assistant/ask-with-pdf"), any(), eq(JsonNode.class)))
                .thenThrow(new RestClientException("down"));
        RagAskResponse ragFallback = orchestrationService.askWithPdfRag("Why?", null, null, null, null, null, null);
        assertEquals("DETERMINISTIC_FALLBACK", ragFallback.getMode());
        assertTrue(ragFallback.getAnswer().contains("Course Content"));

        // suggestSubtopicTags HTTP 200 & fallback
        JsonNode tagsJson = objectMapper.readTree("{\"suggestions\":[{\"slug\":\"consensus\",\"confidence\":0.9}]}");
        when(restTemplate.postForEntity(eq("http://ai.local/adaptive/auto-tag"), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(tagsJson));
        List<Map<String, Object>> tags = orchestrationService.suggestSubtopicTags("What is Paxos?", List.of("consensus"));
        assertEquals(1, tags.size());
        when(restTemplate.postForEntity(eq("http://ai.local/adaptive/auto-tag"), any(), eq(JsonNode.class)))
                .thenThrow(new RestClientException("down"));
        assertTrue(orchestrationService.suggestSubtopicTags("q", List.of()).isEmpty());

        // explainAdaptiveMistake HTTP 200 & fallback
        JsonNode explainJson = objectMapper.readTree("{\"explanation\":\"Quorum requires floor(N/2)+1\"}");
        when(restTemplate.postForEntity(eq("http://ai.local/adaptive/explain-mistake"), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(explainJson));
        assertEquals("Quorum requires floor(N/2)+1",
                orchestrationService.explainAdaptiveMistake("Q", "N/2", "N/2+1", "v1", "Paxos"));

        when(restTemplate.postForEntity(eq("http://ai.local/adaptive/explain-mistake"), any(), eq(JsonNode.class)))
                .thenThrow(new RestClientException("down"));
        String fallbackExp = orchestrationService.explainAdaptiveMistake("Q", "Wrong", "Right", null, null);
        assertTrue(fallbackExp.contains("Wrong"));
        assertTrue(fallbackExp.contains("Right"));
    }

    @Test
    void testHttpAssistantNonSynthesizeUrlBadJsonAndSummaryTruncation() throws Exception {
        RestTemplate restTemplate = org.mockito.Mockito.mock(RestTemplate.class);
        ReflectionTestUtils.setField(orchestrationService, "restTemplate", restTemplate);
        ReflectionTestUtils.setField(orchestrationService, "aiServiceUrl", "http://ai.local/api");

        JsonNode tutorBody = objectMapper.readTree("{\"response\":\"HTTP Tutor Answer\"}");
        JsonNode blankBody = objectMapper.readTree("{\"response\":\"   \"}");

        // HTTP 200 on non-/synthesize URL returns JSON response directly
        when(restTemplate.postForEntity(eq("http://ai.local/api/assistant"), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(tutorBody));
        assertEquals("HTTP Tutor Answer",
                orchestrationService.generateAssistantResponse("Hi", "OS", "Locks", "Mutex"));

        // Blank response triggers dynamic reply filtering "Attached Materials:" and capping at 3 quoted lines
        when(restTemplate.postForEntity(eq("http://ai.local/api/assistant"), any(), eq(JsonNode.class)))
                .thenReturn(ResponseEntity.ok(blankBody));
        String dyn = orchestrationService.generateAssistantResponse(
                null, null, null,
                "Attached Materials: ignore\nLine1\n\nLine2\nLine3\nLine4");
        assertTrue(dyn.contains("Course Content"));
        assertFalse(dyn.contains("Attached Materials: ignore"));
        assertTrue(dyn.contains("> Line3"));
        assertFalse(dyn.contains("> Line4"));

        // Summary truncation >250 chars vs null snippet & title
        String longSnippet = "A".repeat(260);
        var truncated = orchestrationService.generateContextualSummary(1, "NOTES", 2, null, longSnippet);
        assertEquals("Module", truncated.getSourceTitle());
        assertTrue(truncated.getSummary().contains("A".repeat(250) + "..."));

        var noSnippet = orchestrationService.generateContextualSummary(1, "NOTES", 2, "Locks", null);
        assertFalse(noSnippet.getSummary().contains("Key topics and grounded"));

        // Non-JSON response in generateSynthesis falls back safely to defaults; bad glossaryJson in mapToResponse caught
        when(lessonRepository.findById(101)).thenReturn(Optional.of(lesson));
        when(contextPyramidService.assembleContextPyramid(any(), any(), any(), any(), any(), any()))
                .thenReturn(Map.of("course", Map.of("title", "OS"), "trajectory", Map.of("lesson_title", "Locks")));
        when(restTemplate.postForEntity(eq("http://ai.local/api"), any(), eq(String.class)))
                .thenReturn(ResponseEntity.ok("not-valid-json{"));
        when(synthesisRepository.save(any(AiLectureSynthesis.class))).thenAnswer(inv -> inv.getArgument(0));
        AiSynthesisResponse badJsonResp = orchestrationService.generateSynthesis(101, 5, new AiSynthesisRequest());
        assertEquals("Synthesis generation completed.", badJsonResp.getExecutiveSummary());

        AiLectureSynthesis brokenCols = new AiLectureSynthesis();
        brokenCols.setId(999);
        brokenCols.setGlossaryJson("{broken-json");
        AiSynthesisResponse mapped = orchestrationService.mapToResponse(brokenCols, "L");
        assertNull(mapped.getGlossary());
    }
}
