package com.olp.service;

import com.olp.dto.AiQuestionDraftDto;

import java.util.List;
import java.util.Map;

/**
 * NFR-29: Internal abstraction layer isolating Instructor AI Copilot business logic
 * from any specific external AI provider or HTTP transport.
 */
public interface InstructorAiProvider {

    QuestionSuggestionResult suggestQuizQuestions(QuestionSuggestionCommand command);

    PerformanceSummaryResult summarizePerformanceTrends(PerformanceSummaryCommand command);

    record QuestionSuggestionCommand(
            String transcriptText,
            String videoId,
            String lessonTitle,
            int count,
            List<String> questionTypes,
            String difficulty
    ) {
    }

    record QuestionSuggestionResult(
            List<AiQuestionDraftDto> drafts,
            String mode,
            boolean degraded,
            String notice
    ) {
    }

    record PerformanceSummaryCommand(
            String courseTitle,
            Map<String, Object> anonymizedMetrics
    ) {
    }

    record PerformanceSummaryResult(
            List<String> strengths,
            List<String> weakTopics,
            String atRiskSummary,
            List<String> recommendedActions,
            String label,
            String mode,
            boolean degraded,
            String notice
    ) {
    }
}
