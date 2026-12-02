package com.olp.dto;

import java.util.List;

/**
 * Request DTO for FR-I55 instructor review gate on FR-I54 AI Performance Trend Summaries.
 * Supports decision = EDIT | ACCEPT | DISCARD.
 */
public class AiPerformanceSummaryReviewRequest {

    private String decision;
    private List<String> strengths;
    private List<String> weakTopics;
    private String atRiskSummary;
    private List<String> recommendedActions;
    private String instructorNotes;

    public AiPerformanceSummaryReviewRequest() {
    }

    public String getDecision() {
        return decision;
    }

    public void setDecision(String decision) {
        this.decision = decision;
    }

    public List<String> getStrengths() {
        return strengths;
    }

    public void setStrengths(List<String> strengths) {
        this.strengths = strengths;
    }

    public List<String> getWeakTopics() {
        return weakTopics;
    }

    public void setWeakTopics(List<String> weakTopics) {
        this.weakTopics = weakTopics;
    }

    public String getAtRiskSummary() {
        return atRiskSummary;
    }

    public void setAtRiskSummary(String atRiskSummary) {
        this.atRiskSummary = atRiskSummary;
    }

    public List<String> getRecommendedActions() {
        return recommendedActions;
    }

    public void setRecommendedActions(List<String> recommendedActions) {
        this.recommendedActions = recommendedActions;
    }

    public String getInstructorNotes() {
        return instructorNotes;
    }

    public void setInstructorNotes(String instructorNotes) {
        this.instructorNotes = instructorNotes;
    }
}
