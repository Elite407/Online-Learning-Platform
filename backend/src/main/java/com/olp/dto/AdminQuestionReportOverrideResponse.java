package com.olp.dto;

/**
 * ADM-040 (FR-A16): Combined response for admin override and optional re-grading of a question report.
 */
public class AdminQuestionReportOverrideResponse {

    private ReportedQuestionDetailResponse report;
    private ApplyQuestionCorrectionResponse correctionResult;
    private String message;

    public AdminQuestionReportOverrideResponse() {}

    public AdminQuestionReportOverrideResponse(ReportedQuestionDetailResponse report,
                                               ApplyQuestionCorrectionResponse correctionResult,
                                               String message) {
        this.report = report;
        this.correctionResult = correctionResult;
        this.message = message;
    }

    public ReportedQuestionDetailResponse getReport() { return report; }
    public void setReport(ReportedQuestionDetailResponse report) { this.report = report; }

    public ApplyQuestionCorrectionResponse getCorrectionResult() { return correctionResult; }
    public void setCorrectionResult(ApplyQuestionCorrectionResponse correctionResult) { this.correctionResult = correctionResult; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
