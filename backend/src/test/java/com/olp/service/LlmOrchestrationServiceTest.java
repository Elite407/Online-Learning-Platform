package com.olp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.olp.dto.AiSynthesisRequest;
import com.olp.dto.AiSynthesisResponse;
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

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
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
}
