package com.olp.controller;

import com.olp.dto.MissedQuestionMetricDto;
import com.olp.dto.MissedTopicsAiFeedDto;
import com.olp.dto.MissedTopicsAnalyticsResponse;
import com.olp.entity.User;
import com.olp.service.InstructorMissedTopicsService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Step 59 / FR-I46 — Commonly Missed Topics & Questions Analytics Controller.
 * Restricted strictly to course instructors and admins (DR-05, NFR-30).
 */
@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('instructor') or hasRole('admin')")
public class InstructorMissedTopicsController {

    private final InstructorMissedTopicsService missedTopicsService;

    public InstructorMissedTopicsController(InstructorMissedTopicsService missedTopicsService) {
        this.missedTopicsService = missedTopicsService;
    }

    /**
     * GET /api/instructor/courses/{courseId}/analytics/missed-topics
     * Computes per-question accuracy, per-topic/tag wrong rates, top-N missed items with
     * Question Bank links, ambiguity flags, and an AI summary feed (FR-I46, FR-I54).
     */
    @GetMapping("/instructor/courses/{courseId}/analytics/missed-topics")
    public ResponseEntity<MissedTopicsAnalyticsResponse> getMissedTopicsAnalytics(
            @PathVariable Integer courseId,
            @RequestParam(name = "topN", required = false) Integer topN,
            @RequestParam(name = "assessmentType", required = false, defaultValue = "ALL") String assessmentType,
            @RequestParam(name = "assessmentId", required = false) Integer assessmentId,
            @RequestParam(name = "startDate", required = false) String startDate,
            @RequestParam(name = "endDate", required = false) String endDate,
            @RequestParam(name = "publishedOnly", required = false, defaultValue = "false") Boolean publishedOnly,
            @RequestParam(name = "ambiguousThreshold", required = false) Double ambiguousThreshold,
            @RequestParam(name = "minAttempts", required = false) Integer minAttempts,
            Authentication authentication) {

        User currentUser = missedTopicsService.resolveUser(authentication);
        MissedTopicsAnalyticsResponse response = missedTopicsService.getMissedTopicsAnalytics(
                currentUser, courseId, topN, assessmentType, assessmentId,
                startDate, endDate, publishedOnly, ambiguousThreshold, minAttempts);
        return ResponseEntity.ok(response);
    }

    /**
     * GET /api/instructor/courses/{courseId}/analytics/missed-topics/questions
     * Lists the top-N commonly missed questions (or only flagged possibly-ambiguous questions)
     * with direct links to FR-I24 Question Bank entries.
     */
    @GetMapping("/instructor/courses/{courseId}/analytics/missed-topics/questions")
    public ResponseEntity<List<MissedQuestionMetricDto>> getMissedQuestions(
            @PathVariable Integer courseId,
            @RequestParam(name = "topN", required = false) Integer topN,
            @RequestParam(name = "assessmentType", required = false, defaultValue = "ALL") String assessmentType,
            @RequestParam(name = "assessmentId", required = false) Integer assessmentId,
            @RequestParam(name = "startDate", required = false) String startDate,
            @RequestParam(name = "endDate", required = false) String endDate,
            @RequestParam(name = "publishedOnly", required = false, defaultValue = "false") Boolean publishedOnly,
            @RequestParam(name = "ambiguousOnly", required = false, defaultValue = "false") Boolean ambiguousOnly,
            @RequestParam(name = "ambiguousThreshold", required = false) Double ambiguousThreshold,
            @RequestParam(name = "minAttempts", required = false) Integer minAttempts,
            Authentication authentication) {

        User currentUser = missedTopicsService.resolveUser(authentication);
        List<MissedQuestionMetricDto> questions = missedTopicsService.getMissedQuestions(
                currentUser, courseId, topN, assessmentType, assessmentId,
                startDate, endDate, publishedOnly, ambiguousOnly, ambiguousThreshold, minAttempts);
        return ResponseEntity.ok(questions);
    }

    /**
     * GET /api/instructor/courses/{courseId}/analytics/missed-topics/ai-feed
     * Exposes a concise structured feed of missed topics and ambiguous questions for FR-I54 AI summaries.
     */
    @GetMapping("/instructor/courses/{courseId}/analytics/missed-topics/ai-feed")
    public ResponseEntity<MissedTopicsAiFeedDto> getMissedTopicsAiFeed(
            @PathVariable Integer courseId,
            @RequestParam(name = "topN", required = false) Integer topN,
            @RequestParam(name = "assessmentType", required = false, defaultValue = "ALL") String assessmentType,
            @RequestParam(name = "assessmentId", required = false) Integer assessmentId,
            @RequestParam(name = "startDate", required = false) String startDate,
            @RequestParam(name = "endDate", required = false) String endDate,
            @RequestParam(name = "publishedOnly", required = false, defaultValue = "false") Boolean publishedOnly,
            Authentication authentication) {

        User currentUser = missedTopicsService.resolveUser(authentication);
        MissedTopicsAiFeedDto feed = missedTopicsService.getMissedTopicsAiFeed(
                currentUser, courseId, topN, assessmentType, assessmentId,
                startDate, endDate, publishedOnly);
        return ResponseEntity.ok(feed);
    }
}
