package com.olp.controller;

import com.olp.dto.AiPerformanceSummaryResponse;
import com.olp.dto.AiPerformanceSummaryReviewRequest;
import com.olp.dto.AiQuestionDraftDto;
import com.olp.dto.AiQuestionReviewDecisionResponse;
import com.olp.dto.AiQuestionReviewRequest;
import com.olp.dto.AiQuestionSuggestionRequest;
import com.olp.dto.AiQuestionSuggestionResponse;
import com.olp.entity.User;
import com.olp.service.InstructorAiSuggestionService;
import com.olp.service.InstructorAnalyticsSummaryService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Instructor AI Copilot REST Controller (Steps 67, 68, 69 — FR-I53, FR-I54, FR-I55).
 */
@RestController
@RequestMapping("/api/instructor/ai")
@PreAuthorize("hasRole('instructor') or hasRole('admin')")
public class InstructorAiCopilotController {

    private final InstructorAiSuggestionService suggestionService;
    private final InstructorAnalyticsSummaryService analyticsSummaryService;

    public InstructorAiCopilotController(
            InstructorAiSuggestionService suggestionService,
            InstructorAnalyticsSummaryService analyticsSummaryService) {
        this.suggestionService = suggestionService;
        this.analyticsSummaryService = analyticsSummaryService;
    }

    /**
     * Step 67 / FR-I53: Generate N unsaved draft quiz questions grounded in a course Lesson or Lecture.
     */
    @PostMapping("/courses/{courseId}/question-suggestions")
    public ResponseEntity<AiQuestionSuggestionResponse> suggestQuizQuestions(
            @PathVariable Integer courseId,
            @RequestBody(required = false) AiQuestionSuggestionRequest request,
            Authentication authentication) {
        User currentUser = suggestionService.resolveUser(authentication);
        AiQuestionSuggestionResponse response = suggestionService.suggestQuestions(currentUser, courseId, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Inspect a staged unsaved AI question draft before deciding.
     */
    @GetMapping("/question-drafts/{draftId}")
    public ResponseEntity<AiQuestionDraftDto> getQuestionDraft(
            @PathVariable String draftId,
            Authentication authentication) {
        User currentUser = suggestionService.resolveUser(authentication);
        return ResponseEntity.ok(suggestionService.getDraft(currentUser, draftId));
    }

    /**
     * Step 68 / FR-I55: Edit, accept (persist to Question Bank or target Quiz), or reject an AI question draft.
     */
    @PostMapping("/question-drafts/{draftId}/review")
    public ResponseEntity<AiQuestionReviewDecisionResponse> reviewQuestionDraft(
            @PathVariable String draftId,
            @RequestBody AiQuestionReviewRequest request,
            Authentication authentication) {
        User currentUser = suggestionService.resolveUser(authentication);
        AiQuestionReviewDecisionResponse response = suggestionService.reviewDraft(currentUser, draftId, request);
        return ResponseEntity.ok(response);
    }

    /**
     * Step 69 / FR-I54: Generate or retrieve an anonymized, "AI-generated" cohort performance trend summary.
     */
    @GetMapping("/courses/{courseId}/performance-summary")
    public ResponseEntity<AiPerformanceSummaryResponse> getPerformanceSummary(
            @PathVariable Integer courseId,
            @RequestParam(name = "refresh", defaultValue = "false") boolean refresh,
            @RequestParam(name = "assessmentType", required = false) String assessmentType,
            @RequestParam(name = "publishedOnly", required = false) Boolean publishedOnly,
            Authentication authentication) {
        User currentUser = analyticsSummaryService.resolveUser(authentication);
        AiPerformanceSummaryResponse response = analyticsSummaryService.getPerformanceTrendSummary(
                currentUser, courseId, refresh, assessmentType, publishedOnly);
        return ResponseEntity.ok(response);
    }

    /**
     * Step 68 & 69 / FR-I55: Edit, accept, or discard an AI performance trend summary.
     */
    @PostMapping("/performance-summaries/{summaryId}/review")
    public ResponseEntity<AiPerformanceSummaryResponse> reviewPerformanceSummary(
            @PathVariable String summaryId,
            @RequestBody AiPerformanceSummaryReviewRequest request,
            Authentication authentication) {
        User currentUser = analyticsSummaryService.resolveUser(authentication);
        AiPerformanceSummaryResponse response = analyticsSummaryService.reviewPerformanceSummary(
                currentUser, summaryId, request);
        return ResponseEntity.ok(response);
    }
}
