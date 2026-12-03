package com.olp.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.olp.dto.AiQuestionDraftDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * NFR-29 / NFR-04 implementation of {@link InstructorAiProvider} talking to the Python Flask AI microservice.
 * Strictly enforces a <= 5-second HTTP connect and read timeout and degrades gracefully without crashing.
 */
@Component
public class FlaskInstructorAiClient implements InstructorAiProvider {

    private static final Logger log = LoggerFactory.getLogger(FlaskInstructorAiClient.class);

    public static final int MAX_TIMEOUT_MS = 5000;
    public static final int DEFAULT_CONNECT_TIMEOUT_MS = 2000;
    public static final int DEFAULT_READ_TIMEOUT_MS = 4800;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final String aiServiceBaseUrl;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;

    @Autowired
    public FlaskInstructorAiClient(
            ObjectMapper objectMapper,
            @Value("${app.ai.service-url:http://localhost:8000}") String aiServiceBaseUrl,
            @Value("${app.ai.instructor.connect-timeout-ms:2000}") int connectTimeoutMs,
            @Value("${app.ai.instructor.read-timeout-ms:4800}") int readTimeoutMs) {
        this.objectMapper = objectMapper;
        this.aiServiceBaseUrl = normalizeBaseUrl(aiServiceBaseUrl);
        this.connectTimeoutMs = clampTimeout(connectTimeoutMs, DEFAULT_CONNECT_TIMEOUT_MS);
        this.readTimeoutMs = clampTimeout(readTimeoutMs, DEFAULT_READ_TIMEOUT_MS);

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(this.connectTimeoutMs);
        factory.setReadTimeout(this.readTimeoutMs);
        this.restTemplate = new RestTemplate(factory);
    }

    /**
     * Package-private constructor for unit tests injecting a mock {@link RestTemplate}.
     */
    FlaskInstructorAiClient(RestTemplate restTemplate, ObjectMapper objectMapper, String aiServiceBaseUrl) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.aiServiceBaseUrl = normalizeBaseUrl(aiServiceBaseUrl);
        this.connectTimeoutMs = DEFAULT_CONNECT_TIMEOUT_MS;
        this.readTimeoutMs = DEFAULT_READ_TIMEOUT_MS;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    @Override
    public QuestionSuggestionResult suggestQuizQuestions(QuestionSuggestionCommand command) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("transcriptText", command.transcriptText());
        payload.put("videoId", command.videoId());
        payload.put("lessonTitle", command.lessonTitle());
        payload.put("count", command.count());
        payload.put("questionTypes", command.questionTypes());
        payload.put("difficulty", command.difficulty());

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

            ResponseEntity<String> response = restTemplate.postForEntity(
                    aiServiceBaseUrl + "/instructor/suggest-questions",
                    entity,
                    String.class
            );

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                return buildFallbackQuestions(command, "AI service returned an empty or non-2xx response; generated offline draft templates for review.");
            }

            Map<String, Object> body = objectMapper.readValue(response.getBody(), new TypeReference<>() {});
            Object rawQuestions = body.get("questions");
            List<AiQuestionDraftDto> drafts = parseDraftQuestions(rawQuestions, command.difficulty());
            if (drafts.isEmpty()) {
                return buildFallbackQuestions(command, "AI service returned no parseable question drafts; generated offline draft templates for review.");
            }

            String mode = body.get("mode") != null ? String.valueOf(body.get("mode")) : "FLASK_AI";
            return new QuestionSuggestionResult(drafts, mode, false, null);
        } catch (RestClientException ex) {
            log.warn("Instructor AI question suggestion timed out or failed (NFR-04 <=5s): {}", ex.getMessage());
            return buildFallbackQuestions(
                    command,
                    "AI provider is temporarily unavailable or exceeded the 5-second budget; returned editable fallback drafts for review."
            );
        } catch (Exception ex) {
            log.warn("Unexpected error parsing AI question suggestions: {}", ex.getMessage());
            return buildFallbackQuestions(
                    command,
                    "Could not parse AI provider output; returned editable fallback drafts for review."
            );
        }
    }

    @Override
    public PerformanceSummaryResult summarizePerformanceTrends(PerformanceSummaryCommand command) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("courseTitle", command.courseTitle());
        payload.put("aggregatedMetrics", command.anonymizedMetrics());

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(payload, headers);

            ResponseEntity<String> response = restTemplate.postForEntity(
                    aiServiceBaseUrl + "/instructor/performance-summary",
                    entity,
                    String.class
            );

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                return buildFallbackSummary(command, "AI service returned an empty response; generated an anonymized heuristic summary.");
            }

            Map<String, Object> body = objectMapper.readValue(response.getBody(), new TypeReference<>() {});
            List<String> strengths = toStringList(body.get("strengths"));
            List<String> weakTopics = toStringList(body.get("weakTopics"));
            String atRiskSummary = body.get("atRiskSummary") != null ? String.valueOf(body.get("atRiskSummary")) : "";
            List<String> recommendedActions = toStringList(body.get("recommendedActions"));
            String label = body.get("label") != null ? String.valueOf(body.get("label")) : "AI-generated";
            String mode = body.get("mode") != null ? String.valueOf(body.get("mode")) : "FLASK_AI";

            if (strengths.isEmpty() && weakTopics.isEmpty() && atRiskSummary.isBlank()) {
                return buildFallbackSummary(command, "AI service returned an incomplete summary; generated an anonymized heuristic summary.");
            }

            return new PerformanceSummaryResult(
                    strengths,
                    weakTopics,
                    atRiskSummary,
                    recommendedActions,
                    label,
                    mode,
                    false,
                    null
            );
        } catch (RestClientException ex) {
            log.warn("Instructor AI performance summary timed out or failed (NFR-04 <=5s): {}", ex.getMessage());
            return buildFallbackSummary(
                    command,
                    "AI provider is temporarily unavailable or exceeded the 5-second budget; generated an anonymized fallback summary."
            );
        } catch (Exception ex) {
            log.warn("Unexpected error parsing AI performance summary: {}", ex.getMessage());
            return buildFallbackSummary(
                    command,
                    "Could not parse AI provider summary; generated an anonymized fallback summary."
            );
        }
    }

    private List<AiQuestionDraftDto> parseDraftQuestions(Object rawQuestions, String defaultDifficulty) {
        List<AiQuestionDraftDto> drafts = new ArrayList<>();
        if (!(rawQuestions instanceof List<?> list)) {
            return drafts;
        }
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            Object textObj = map.get("questionText");
            String text = textObj != null ? String.valueOf(textObj).trim() : "";
            if (text.isEmpty()) {
                continue;
            }
            AiQuestionDraftDto dto = new AiQuestionDraftDto();
            dto.setQuestionText(text);
            dto.setQuestionType(map.get("questionType") != null ? String.valueOf(map.get("questionType")).trim().toUpperCase() : "MULTIPLE_CHOICE");
            dto.setOptions(toStringList(map.get("options")));
            dto.setCorrectAnswer(map.get("correctAnswer") != null ? String.valueOf(map.get("correctAnswer")) : "");
            dto.setNumericalTolerance(toBigDecimal(map.get("numericalTolerance")));
            dto.setGradingRubric(map.get("gradingRubric") != null ? String.valueOf(map.get("gradingRubric")) : null);
            dto.setExplanation(map.get("explanation") != null ? String.valueOf(map.get("explanation")) : "");
            dto.setDifficulty(map.get("difficulty") != null ? String.valueOf(map.get("difficulty")).trim().toUpperCase() : defaultDifficulty);
            dto.setOrigin("AI_GENERATED");
            dto.setReviewStatus("DRAFT");
            drafts.add(dto);
        }
        return drafts;
    }

    private QuestionSuggestionResult buildFallbackQuestions(QuestionSuggestionCommand command, String notice) {
        List<String> types = (command.questionTypes() != null && !command.questionTypes().isEmpty())
                ? command.questionTypes()
                : List.of("MULTIPLE_CHOICE");
        int count = Math.max(1, Math.min(20, command.count()));
        String title = (command.lessonTitle() != null && !command.lessonTitle().isBlank())
                ? command.lessonTitle().trim()
                : "Selected Lesson";
        String difficulty = (command.difficulty() != null && !command.difficulty().isBlank())
                ? command.difficulty().trim().toUpperCase()
                : "MEDIUM";

        List<AiQuestionDraftDto> drafts = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String type = types.get(i % types.size()).trim().toUpperCase();
            int num = i + 1;
            AiQuestionDraftDto dto = new AiQuestionDraftDto();
            dto.setQuestionType(type);
            dto.setDifficulty(difficulty);
            dto.setOrigin("AI_GENERATED");
            dto.setReviewStatus("DRAFT");

            switch (type) {
                case "MULTIPLE_SELECT" -> {
                    dto.setQuestionText("[" + difficulty + "] Select all statements that accurately apply to " + title + " (Draft #" + num + ").");
                    dto.setOptions(List.of(
                            "Follows the core principle introduced in " + title,
                            "Handles boundary cases discussed in the lesson",
                            "Ignores validation constraints",
                            "Contradicts the primary definition"
                    ));
                    dto.setCorrectAnswer("Follows the core principle introduced in " + title + ", Handles boundary cases discussed in the lesson");
                    dto.setExplanation("Fallback draft for instructor review and editing before publishing.");
                }
                case "TRUE_FALSE" -> {
                    dto.setQuestionText("[" + difficulty + "] True or False: The core principle in " + title + " requires verifying preconditions before execution (Draft #" + num + ").");
                    dto.setOptions(List.of("True", "False"));
                    dto.setCorrectAnswer("True");
                    dto.setExplanation("Verify statement accuracy against " + title + " before accepting.");
                }
                case "NUMERICAL" -> {
                    dto.setQuestionText("[" + difficulty + "] Compute the expected numerical result for worked scenario #" + num + " from " + title + ".");
                    dto.setOptions(List.of());
                    dto.setCorrectAnswer(String.valueOf(num * 2));
                    dto.setNumericalTolerance(new BigDecimal("0.05"));
                    dto.setExplanation("Replace the placeholder expected number and tolerance with your lesson value.");
                }
                case "DESCRIPTIVE" -> {
                    dto.setQuestionText("[" + difficulty + "] Explain the key trade-offs and practical applications of " + title + " (Draft #" + num + ").");
                    dto.setOptions(List.of());
                    dto.setCorrectAnswer("");
                    dto.setGradingRubric("40% accurate definition, 30% concrete example from " + title + ", 30% trade-off analysis.");
                    dto.setExplanation("Requires manual instructor grading using the rubric.");
                }
                default -> {
                    dto.setQuestionType("MULTIPLE_CHOICE");
                    dto.setQuestionText("[" + difficulty + "] Which option best summarizes a core concept from " + title + " (Draft #" + num + ")?");
                    dto.setOptions(List.of(
                            "Directly reflects the primary concept taught in " + title,
                            "Relies on an unsupported assumption",
                            "Applies only to unrelated domains",
                            "Skips required verification steps"
                    ));
                    dto.setCorrectAnswer("Directly reflects the primary concept taught in " + title);
                    dto.setExplanation("Fallback draft generated while AI service was unreachable; review and edit before accepting.");
                }
            }
            drafts.add(dto);
        }

        return new QuestionSuggestionResult(drafts, "FALLBACK_LOCAL", true, notice);
    }

    private PerformanceSummaryResult buildFallbackSummary(PerformanceSummaryCommand command, String notice) {
        Map<String, Object> m = command.anonymizedMetrics() != null ? command.anonymizedMetrics() : Map.of();
        double accuracy = toDouble(m.get("overallCohortAccuracyPercentage"));
        double passRate = toDouble(m.get("cohortPassRatePercentage"));
        double completion = toDouble(m.get("averageCourseCompletionPercentage"));
        long enrolled = toLong(m.get("totalEnrolledStudents"));
        long atRisk = toLong(m.get("atRiskStudentCount"));
        List<String> priorityTopics = toStringList(m.get("priorityReviewTopics"));

        List<String> strengths = new ArrayList<>();
        strengths.add(String.format("Overall cohort accuracy is %.1f%% with a %.1f%% quiz pass rate.", accuracy, passRate));
        if (completion >= 60.0) {
            strengths.add(String.format("Average course completion stands at %.1f%% across %d enrolled learners.", completion, enrolled));
        }

        List<String> weakTopics = priorityTopics.isEmpty()
                ? List.of("No priority weak topics flagged yet from evaluated responses.")
                : priorityTopics;

        String atRiskSummary = String.format(
                "%d of %d enrolled learners show at-risk indicators (low completion or failing quiz attempts). Average completion is %.1f%%.",
                atRisk, enrolled, completion
        );

        List<String> actions = new ArrayList<>();
        if (!priorityTopics.isEmpty()) {
            actions.add("Schedule targeted review material for: " + String.join(", ", priorityTopics.subList(0, Math.min(3, priorityTopics.size()))) + ".");
        }
        if (atRisk > 0) {
            actions.add("Follow up with an anonymized cohort check-in and formative practice quiz for at-risk learners.");
        }
        if (actions.isEmpty()) {
            actions.add("Continue monitoring cohort quiz accuracy and completion trends.");
        }

        return new PerformanceSummaryResult(
                strengths,
                weakTopics,
                atRiskSummary,
                actions,
                "AI-generated",
                "FALLBACK_LOCAL",
                true,
                notice
        );
    }

    private static int clampTimeout(int configured, int defaultValue) {
        if (configured <= 0) {
            return defaultValue;
        }
        return Math.min(configured, MAX_TIMEOUT_MS);
    }

    private static String normalizeBaseUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return "http://localhost:8000";
        }
        String trimmed = raw.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private static List<String> toStringList(Object obj) {
        List<String> out = new ArrayList<>();
        if (obj instanceof List<?> list) {
            for (Object item : list) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    out.add(String.valueOf(item).trim());
                }
            }
        }
        return out;
    }

    private static BigDecimal toBigDecimal(Object val) {
        if (val == null) {
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(val).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static double toDouble(Object val) {
        if (val instanceof Number n) {
            return n.doubleValue();
        }
        if (val == null) {
            return 0.0;
        }
        try {
            return Double.parseDouble(String.valueOf(val));
        } catch (NumberFormatException ex) {
            return 0.0;
        }
    }

    private static long toLong(Object val) {
        if (val instanceof Number n) {
            return n.longValue();
        }
        if (val == null) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(val));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }
}
