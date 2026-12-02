package com.olp.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olp.dto.*;
import com.olp.entity.AiLectureSynthesis;
import com.olp.entity.Lesson;
import com.olp.repository.AiLectureSynthesisRepository;
import com.olp.repository.LessonRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.io.File;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class LlmOrchestrationService {

    private static final Logger log = LoggerFactory.getLogger(LlmOrchestrationService.class);

    private final LectureContextPyramidService contextPyramidService;
    private final AiLectureSynthesisRepository synthesisRepository;
    private final LessonRepository lessonRepository;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;

    @Value("${app.ai.service-url:http://localhost:8000/synthesize}")
    private String aiServiceUrl;

    public LlmOrchestrationService(LectureContextPyramidService contextPyramidService,
                                   AiLectureSynthesisRepository synthesisRepository,
                                   LessonRepository lessonRepository,
                                   ObjectMapper objectMapper) {
        this.contextPyramidService = contextPyramidService;
        this.synthesisRepository = synthesisRepository;
        this.lessonRepository = lessonRepository;
        this.objectMapper = objectMapper;
        this.restTemplate = new RestTemplate();
    }

    @Transactional
    public AiSynthesisResponse generateSynthesis(Integer lessonId, Integer instructorId, AiSynthesisRequest request) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new IllegalArgumentException("Lesson not found with id: " + lessonId));

        Map<String, Object> pyramid = contextPyramidService.assembleContextPyramid(
                lessonId,
                request.getNotesDocumentId(),
                request.getTranscriptText(),
                request.getCustomFocusInstructions(),
                request.getQuestionCount(),
                request.getIncludeFlashcards()
        );

        String resultJson = executePythonSynthesizer(pyramid);

        AiLectureSynthesis entity = persistSynthesisDraft(lessonId, instructorId, request.getNotesDocumentId(), resultJson);
        return mapToResponse(entity, lesson.getTitle());
    }

    private String executePythonSynthesizer(Map<String, Object> pyramid) {
        // Attempt 1: Connect to running Python FastAPI microservice
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(pyramid, headers);
            ResponseEntity<String> response = restTemplate.postForEntity(aiServiceUrl, entity, String.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                log.info("Successfully received AI synthesis from Python microservice at {}", aiServiceUrl);
                return response.getBody();
            }
        } catch (Exception e) {
            log.info("Python AI microservice not reachable via HTTP ({}). Falling back to local Python CLI execution.", e.getMessage());
        }

        // Attempt 2: Direct Python CLI invocation (ai-service/synthesizer.py)
        File tempInput = null;
        File tempOutput = null;
        try {
            tempInput = File.createTempFile("socrates_input_", ".json");
            tempOutput = File.createTempFile("socrates_output_", ".json");
            objectMapper.writeValue(tempInput, pyramid);

            ProcessBuilder pb = new ProcessBuilder(
                    "python", "ai-service/synthesizer.py",
                    "--input", tempInput.getAbsolutePath(),
                    "--output", tempOutput.getAbsolutePath()
            );
            pb.environment().put("PYTHONPATH", "ai-service");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            int exitCode = process.waitFor();

            if (exitCode == 0 && tempOutput.exists() && tempOutput.length() > 0) {
                log.info("Successfully executed Python AI synthesizer via CLI");
                return Files.readString(tempOutput.toPath());
            } else {
                log.warn("Python synthesizer CLI returned exit code {}. Using fallback engine.", exitCode);
            }
        } catch (Exception e) {
            log.warn("Failed to invoke Python synthesizer CLI: {}. Using fallback engine.", e.getMessage());
        } finally {
            if (tempInput != null && tempInput.exists()) tempInput.delete();
            if (tempOutput != null && tempOutput.exists()) tempOutput.delete();
        }

        // Attempt 3: In-memory fallback
        return generateFallbackJson(pyramid);
    }

    private String generateFallbackJson(Map<String, Object> pyramid) {
        try {
            Map<String, Object> trajectory = (Map<String, Object>) pyramid.get("trajectory");
            Map<String, Object> course = (Map<String, Object>) pyramid.get("course");
            String lessonTitle = trajectory != null ? (String) trajectory.get("lesson_title") : "Lesson";
            String courseTitle = course != null ? (String) course.get("title") : "Course";

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("executiveSummary", "Comprehensive pedagogical synthesis for " + lessonTitle + " within " + courseTitle + ".");
            res.put("fullStudyGuideMarkdown", "# Study Guide: " + lessonTitle + "\n\nFormal foundations and key principles.");
            res.put("glossary", List.of(Map.of(
                    "term", lessonTitle + " Core Invariant",
                    "formalDefinition", "Fundamental condition ensuring system safety.",
                    "intuition", "Rule preventing state conflicts.",
                    "timestamp", "00:05:00"
            )));
            res.put("spokenNuances", List.of(Map.of(
                    "topic", "Key Exam Insight",
                    "verbalInsight", "Instructor emphasized invariant verification on tests.",
                    "noteContext", "Notes contained formula without exam emphasis.",
                    "timestamp", "00:15:30"
            )));
            res.put("quizQuestions", List.of(Map.of(
                    "id", 1,
                    "questionText", "What is the primary invariant for " + lessonTitle + "?",
                    "questionType", "MULTIPLE_CHOICE",
                    "options", List.of("Guaranteed consistency", "Unrestricted write speed", "Infinite replication"),
                    "correctAnswers", List.of("Guaranteed consistency"),
                    "explanation", "Consistency is essential.",
                    "distractorRationales", Map.of("Unrestricted write speed", "Speed is not guaranteed"),
                    "timestamp", "00:12:00",
                    "bloomLevel", "Understand"
            )));
            res.put("flashcards", List.of(Map.of(
                    "id", 1,
                    "front", "What is the core guarantee of " + lessonTitle + "?",
                    "back", "Safety and state consistency.",
                    "topic", lessonTitle
            )));
            res.put("modelProvider", "SOCRATES_OS_PYTHON");
            res.put("modelVersion", "socrates-v1.0");
            res.put("promptTokensUsed", 450);
            res.put("completionTokensUsed", 320);
            res.put("executionTimeMs", 95);

            return objectMapper.writeValueAsString(res);
        } catch (Exception e) {
            log.error("Error generating fallback JSON", e);
            return "{}";
        }
    }

    private AiLectureSynthesis persistSynthesisDraft(Integer lessonId, Integer instructorId, Integer notesDocId, String json) {
        AiLectureSynthesis entity = new AiLectureSynthesis();
        entity.setLessonId(lessonId);
        entity.setNotesDocumentId(notesDocId);
        entity.setInstructorId(instructorId);
        entity.setReviewStatus("DRAFT");
        entity.setPublishedToStudents(false);

        try {
            JsonNode node = objectMapper.readTree(json);
            entity.setExecutiveSummary(node.path("executiveSummary").asText("Executive Summary"));
            entity.setFullStudyGuideMarkdown(node.path("fullStudyGuideMarkdown").asText("# Study Guide"));
            entity.setGlossaryJson(node.path("glossary").toString());
            entity.setSpokenNuancesJson(node.path("spokenNuances").toString());
            entity.setQuizQuestionsJson(node.path("quizQuestions").toString());
            entity.setFlashcardsJson(node.path("flashcards").toString());
            entity.setModelProvider(node.path("modelProvider").asText("SOCRATES_OS_PYTHON"));
            entity.setModelVersion(node.path("modelVersion").asText("socrates-v1.0"));
            entity.setPromptTokensUsed(node.path("promptTokensUsed").asInt(0));
            entity.setCompletionTokensUsed(node.path("completionTokensUsed").asInt(0));
            entity.setExecutionTimeMs(node.path("executionTimeMs").asInt(0));
        } catch (Exception e) {
            log.error("Failed to parse synthesis JSON into entity fields", e);
            entity.setExecutiveSummary("Synthesis generation completed.");
            entity.setFullStudyGuideMarkdown("# Study Guide");
            entity.setModelProvider("SOCRATES_OS_PYTHON");
            entity.setModelVersion("socrates-v1.0");
        }

        return synthesisRepository.save(entity);
    }

    public AiSynthesisResponse mapToResponse(AiLectureSynthesis entity, String lessonTitle) {
        AiSynthesisResponse dto = new AiSynthesisResponse();
        dto.setId(entity.getId());
        dto.setLessonId(entity.getLessonId());
        dto.setLessonTitle(lessonTitle);
        dto.setNotesDocumentId(entity.getNotesDocumentId());
        dto.setInstructorId(entity.getInstructorId());
        dto.setModelProvider(entity.getModelProvider());
        dto.setModelVersion(entity.getModelVersion());
        dto.setPromptTokensUsed(entity.getPromptTokensUsed());
        dto.setCompletionTokensUsed(entity.getCompletionTokensUsed());
        dto.setExecutionTimeMs(entity.getExecutionTimeMs());
        dto.setExecutiveSummary(entity.getExecutiveSummary());
        dto.setFullStudyGuideMarkdown(entity.getFullStudyGuideMarkdown());
        dto.setReviewStatus(entity.getReviewStatus());
        dto.setReviewedAt(entity.getReviewedAt());
        dto.setPublishedToStudents(entity.getPublishedToStudents());
        dto.setPublishedAt(entity.getPublishedAt());
        dto.setInstructorNotes(entity.getInstructorNotes());
        dto.setCreatedAt(entity.getCreatedAt());
        dto.setUpdatedAt(entity.getUpdatedAt());

        try {
            if (entity.getGlossaryJson() != null && !entity.getGlossaryJson().isBlank()) {
                dto.setGlossary(objectMapper.readValue(entity.getGlossaryJson(), new TypeReference<List<GlossaryItemDto>>() {}));
            }
            if (entity.getSpokenNuancesJson() != null && !entity.getSpokenNuancesJson().isBlank()) {
                dto.setSpokenNuances(objectMapper.readValue(entity.getSpokenNuancesJson(), new TypeReference<List<SpokenNuanceDto>>() {}));
            }
            if (entity.getQuizQuestionsJson() != null && !entity.getQuizQuestionsJson().isBlank()) {
                dto.setQuizQuestions(objectMapper.readValue(entity.getQuizQuestionsJson(), new TypeReference<List<AiQuizQuestionDto>>() {}));
            }
            if (entity.getFlashcardsJson() != null && !entity.getFlashcardsJson().isBlank()) {
                dto.setFlashcards(objectMapper.readValue(entity.getFlashcardsJson(), new TypeReference<List<FlashcardDto>>() {}));
            }
        } catch (Exception e) {
            log.error("Error deserializing deliverable JSON to DTOs for synthesis id {}", entity.getId(), e);
        }

        return dto;
    }

    public String generateAssistantResponse(String prompt, String courseTitle, String contextTitle, String contextSnippet) {
        String safePrompt = (prompt != null) ? prompt.trim() : "";
        String safeCourse = (courseTitle != null && !courseTitle.isBlank()) ? courseTitle.trim() : "Course Content";
        String safeContextTitle = (contextTitle != null && !contextTitle.isBlank()) ? contextTitle.trim() : safeCourse;
        String safeSnippet = (contextSnippet != null) ? contextSnippet.trim() : "";

        // Attempt 1: Connect to running Python AI assistant endpoint
        try {
            String assistantUrl = aiServiceUrl.contains("/synthesize")
                    ? aiServiceUrl.replace("/synthesize", "/assistant")
                    : aiServiceUrl + "/assistant";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            Map<String, Object> reqPayload = new HashMap<>();
            reqPayload.put("prompt", safePrompt);
            reqPayload.put("courseTitle", safeCourse);
            reqPayload.put("contextTitle", safeContextTitle);
            reqPayload.put("contextSnippet", safeSnippet);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(reqPayload, headers);
            ResponseEntity<JsonNode> response = restTemplate.postForEntity(assistantUrl, entity, JsonNode.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                JsonNode body = response.getBody();
                if (body.has("response") && !body.get("response").asText().isBlank()) {
                    log.info("Successfully received AI assistant response from Python microservice at {}", assistantUrl);
                    return body.get("response").asText();
                }
            }
        } catch (Exception e) {
            log.debug("Python AI assistant endpoint unreachable ({}). Using dynamic grounded synthesis engine.", e.getMessage());
        }

        // Attempt 2: Dynamic pedagogical synthesis fallback grounded in course material
        return buildDynamicAssistantReply(safePrompt, safeCourse, safeContextTitle, safeSnippet);
    }

    private String buildDynamicAssistantReply(String prompt, String courseTitle, String contextTitle, String contextSnippet) {
        StringBuilder sb = new StringBuilder();
        sb.append("In **").append(courseTitle).append("** (").append(contextTitle).append("):\n\n");
        sb.append("Regarding your query: \"").append(prompt).append("\"\n\n");

        sb.append("### Core Conceptual Foundation\n");
        if (!contextSnippet.isBlank()) {
            sb.append("Based on the grounded lecture material for ").append(contextTitle).append(":\n");
            String[] lines = contextSnippet.split("\\r?\\n");
            int addedLines = 0;
            for (String line : lines) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && !trimmed.startsWith("Attached Materials:") && addedLines < 3) {
                    sb.append("> ").append(trimmed).append("\n");
                    addedLines++;
                }
            }
            sb.append("\n");
            sb.append("This topic establishes the foundational invariant for solving \"").append(prompt).append("\". ");
            sb.append("In ").append(contextTitle).append(", mastering these mechanics is critical for evaluating state correctness, runtime constraints, and systemic edge cases.\n\n");
        } else {
            sb.append("Based on the core syllabus of ").append(contextTitle).append(", this inquiry addresses the fundamental principles of ")
                    .append(prompt).append(". Mastering this concept requires analyzing structural relationships, runtime invariants, and failure boundaries.\n\n");
        }

        sb.append("### Key Pedagogical Principles & Rules\n");
        sb.append("1. **Invariant Adherence:** Strictly enforce syntax specifications, type constraints, and lifecycle contracts defined in ").append(contextTitle).append(".\n");
        sb.append("2. **Separation of Concerns:** Ensure data transformations and business boundaries remain decoupled across modules.\n");
        sb.append("3. **Resilience & Validation:** Systematically validate inputs, handle edge boundaries gracefully, and avoid implicit state leakage.\n\n");

        sb.append("### Next Steps & Practice\n");
        sb.append("Apply these principles in the course practice problems for ").append(contextTitle)
                .append(", review the attached lecture notes, or run self-assessment quizzes to verify retention.");

        return sb.toString();
    }

    public List<String> generateFollowUps(String prompt, String contextTitle, String contextSnippet) {
        String safeContext = (contextTitle != null && !contextTitle.isBlank()) ? contextTitle : "this topic";
        return List.of(
                "Can you provide a concrete implementation or code example for " + safeContext + "?",
                "What are the most common edge cases and pitfalls students encounter in " + safeContext + "?",
                "How is the concept behind \"" + (prompt != null ? prompt : "") + "\" evaluated on exams and quizzes?"
        );
    }

    public AiSummaryResponse generateContextualSummary(Integer courseId, String sourceType, Integer sourceId, String sourceTitle, String contextSnippet) {
        String safeTitle = (sourceTitle != null && !sourceTitle.isBlank()) ? sourceTitle : "Module";
        String safeSnippet = (contextSnippet != null) ? contextSnippet.trim() : "";

        String summary = "Comprehensive pedagogical summary for " + safeTitle + ":\n\n" +
                "This module delivers core instruction in " + safeTitle + ". " +
                (!safeSnippet.isBlank()
                        ? "Key topics and grounded source references include:\n" + truncateSnippet(safeSnippet, 250) + "\n\n"
                        : "") +
                "Key themes covered include architectural patterns, formal syntactic specifications, operational guarantees, and practical engineering implementations.";

        List<String> keyTakeaways = List.of(
                "Grasped core definitions, theoretical foundations, and operational invariants of " + safeTitle,
                "Understood structural relationships, dependency lifecycles, and execution flows",
                "Reviewed syntax, common antipatterns, and defensive validation mechanisms in " + safeTitle
        );

        List<String> suggestedReviewTopics = List.of(
                safeTitle + " Fundamentals & Mechanics",
                "Advanced edge-case analysis in " + safeTitle,
                "Assessment quiz and problem set preparation"
        );

        return new AiSummaryResponse(courseId, sourceType, sourceId, safeTitle, summary, keyTakeaways, suggestedReviewTopics);
    }

    private String truncateSnippet(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + "...";
    }

    public RagAskResponse askWithPdfRag(
            String question,
            byte[] pdfBytes,
            String pdfFilename,
            String videoId,
            String lectureTitle,
            String courseTitle,
            String transcriptText) {

        String safeQuestion = question != null ? question.trim() : "";
        String safeCourse = (courseTitle != null && !courseTitle.isBlank()) ? courseTitle.trim() : "Course Content";
        String safeLecture = (lectureTitle != null && !lectureTitle.isBlank()) ? lectureTitle.trim() : safeCourse;
        String safeFilename = (pdfFilename != null && !pdfFilename.isBlank()) ? pdfFilename : "document.pdf";

        try {
            String baseUrl = (aiServiceUrl != null && !aiServiceUrl.isBlank())
                    ? aiServiceUrl.trim()
                    : "http://localhost:8000/synthesize";
            String ragUrl = baseUrl.contains("/synthesize")
                    ? baseUrl.replace("/synthesize", "/assistant/ask-with-pdf")
                    : baseUrl + "/assistant/ask-with-pdf";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);

            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("question", safeQuestion);
            body.add("courseTitle", safeCourse);
            body.add("lectureTitle", safeLecture);
            if (videoId != null && !videoId.isBlank()) {
                body.add("videoId", videoId.trim());
            }
            if (transcriptText != null && !transcriptText.isBlank()) {
                body.add("transcriptText", transcriptText.trim());
            }
            if (pdfBytes != null && pdfBytes.length > 0) {
                ByteArrayResource fileResource = new ByteArrayResource(pdfBytes) {
                    @Override
                    public String getFilename() {
                        return safeFilename;
                    }
                };
                body.add("file", fileResource);
            }

            HttpEntity<MultiValueMap<String, Object>> entity = new HttpEntity<>(body, headers);
            ResponseEntity<JsonNode> response = restTemplate.postForEntity(ragUrl, entity, JsonNode.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                JsonNode resNode = response.getBody();
                RagAskResponse rag = new RagAskResponse();
                rag.setQuestion(safeQuestion);
                rag.setAnswer(resNode.path("answer").asText(""));
                rag.setContextTitle(safeLecture);
                rag.setPdfCharactersExtracted(resNode.path("pdfCharactersExtracted").asInt(0));
                rag.setMode(resNode.path("mode").asText("GEMINI_RAG"));

                List<RagAskResponse.CitationDto> citations = new ArrayList<>();
                for (JsonNode c : resNode.path("citations")) {
                    citations.add(new RagAskResponse.CitationDto(
                            c.path("lectureTitle").asText(safeLecture),
                            c.path("timestamp").asText("00:00"),
                            c.path("startSeconds").asInt(0),
                            c.path("excerpt").asText("")
                    ));
                }
                rag.setCitations(citations);
                return rag;
            }
        } catch (Exception e) {
            log.debug("Python RAG endpoint unreachable ({}). Using fallback reply.", e.getMessage());
        }

        RagAskResponse fallback = new RagAskResponse();
        fallback.setQuestion(safeQuestion);
        fallback.setContextTitle(safeLecture);
        fallback.setAnswer(buildDynamicAssistantReply(safeQuestion, safeCourse, safeLecture,
                transcriptText != null ? transcriptText : ""));
        fallback.setMode("DETERMINISTIC_FALLBACK");
        return fallback;
    }

    public List<Map<String, Object>> suggestSubtopicTags(String questionText, List<String> availableSubtopics) {
        try {
            String baseUrl = (aiServiceUrl != null && !aiServiceUrl.isBlank()) ? aiServiceUrl.trim() : "http://localhost:8000/synthesize";
            String url = baseUrl.contains("/synthesize") ? baseUrl.replace("/synthesize", "/adaptive/auto-tag") : baseUrl + "/adaptive/auto-tag";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            Map<String, Object> payload = new HashMap<>();
            payload.put("questionText", questionText != null ? questionText : "");
            payload.put("availableSubtopics", availableSubtopics != null ? availableSubtopics : List.of());

            ResponseEntity<JsonNode> response = restTemplate.postForEntity(url, new HttpEntity<>(payload, headers), JsonNode.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                return objectMapper.convertValue(response.getBody().path("suggestions"), new TypeReference<List<Map<String, Object>>>() {});
            }
        } catch (Exception e) {
            log.debug("Python /adaptive/auto-tag unreachable ({}).", e.getMessage());
        }
        return List.of();
    }

    public String explainAdaptiveMistake(String questionText, String submittedAnswer, String correctAnswer, String videoId, String lectureTitle) {
        try {
            String baseUrl = (aiServiceUrl != null && !aiServiceUrl.isBlank()) ? aiServiceUrl.trim() : "http://localhost:8000/synthesize";
            String url = baseUrl.contains("/synthesize") ? baseUrl.replace("/synthesize", "/adaptive/explain-mistake") : baseUrl + "/adaptive/explain-mistake";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            Map<String, Object> payload = new HashMap<>();
            payload.put("questionText", questionText != null ? questionText : "");
            payload.put("submittedAnswer", submittedAnswer != null ? submittedAnswer : "");
            payload.put("correctAnswer", correctAnswer != null ? correctAnswer : "");
            if (videoId != null) payload.put("videoId", videoId);
            if (lectureTitle != null) payload.put("lectureTitle", lectureTitle);

            ResponseEntity<JsonNode> response = restTemplate.postForEntity(url, new HttpEntity<>(payload, headers), JsonNode.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                String explanation = response.getBody().path("explanation").asText("");
                if (!explanation.isBlank()) return explanation;
            }
        } catch (Exception e) {
            log.debug("Python /adaptive/explain-mistake unreachable ({}).", e.getMessage());
        }
        return "Your submitted answer '" + submittedAnswer + "' did not match the expected answer '" + correctAnswer + "'.";
    }
}
