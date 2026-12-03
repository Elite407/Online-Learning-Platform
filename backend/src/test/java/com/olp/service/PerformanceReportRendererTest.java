package com.olp.service;

import com.olp.dto.CourseRosterSummaryResponse;
import com.olp.dto.MissedQuestionMetricDto;
import com.olp.dto.MissedTopicMetricDto;
import com.olp.dto.MissedTopicsAnalyticsResponse;
import com.olp.service.PerformanceReportRenderer.AssessmentSummaryRow;
import com.olp.service.PerformanceReportRenderer.PerformanceReportData;
import com.olp.service.PerformanceReportRenderer.StudentAttemptRow;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PerformanceReportRendererTest {

    private final PerformanceReportRenderer renderer = new PerformanceReportRenderer();

    private PerformanceReportData sampleData(int studentRowCount) {
        PerformanceReportData data = new PerformanceReportData();
        data.setCourseId(12);
        data.setCourseTitle("Algorithms — Core (\"Quoted\", =Formula)");
        data.setGeneratedByName("Ada Lovelace");
        data.setGeneratedAt(LocalDateTime.of(2026, 11, 20, 15, 45));
        data.setAssessmentType("ALL");
        data.setStartDate(LocalDateTime.of(2026, 11, 1, 0, 0));
        data.setEndDate(LocalDateTime.of(2026, 11, 20, 23, 59));
        data.setPublishedOnly(true);
        data.setCompletionSummary(new CourseRosterSummaryResponse(12, "Algorithms", 10, 4, 4, 2, 65.5, 8));

        data.setAssessmentSummaries(List.of(
                new AssessmentSummaryRow("QUIZ", 1, "Sorting & Recursion Deep Dive Extended Title",
                        10, 72.5, 95.0, 30.0, 100.0, 80.0)
        ));

        List<StudentAttemptRow> attempts = new ArrayList<>();
        for (int i = 1; i <= studentRowCount; i++) {
            attempts.add(new StudentAttemptRow(
                    "QUIZ", 1, "Sorting Quiz", i,
                    i == 1 ? "=CMD('calc')" : "Student " + i,
                    "s" + i + "@olp.test", 1,
                    i % 2 == 0 ? 85.0 : 35.0, 100.0,
                    i % 2 == 0 ? 85.0 : 35.0, i % 2 == 0,
                    "GRADED", LocalDateTime.of(2026, 11, 10, 10, 0)
            ));
        }
        data.setStudentAttempts(attempts);

        MissedTopicMetricDto topic = new MissedTopicMetricDto();
        topic.setTopic("Dynamic Programming");
        topic.setQuestionCount(4);
        topic.setTotalAttempts(20);
        topic.setCorrectCount(6);
        topic.setMissedCount(14);
        topic.setAccuracyPercentage(30.0);
        topic.setWrongRatePercentage(70.0);
        topic.setAmbiguousQuestionCount(1);
        topic.setSeverity("CRITICAL");

        MissedQuestionMetricDto question = new MissedQuestionMetricDto();
        question.setQuestionId(77);
        question.setTopic("Dynamic Programming");
        question.setDifficulty("HARD");
        question.setAssessmentScope("MIXED");
        question.setTotalAttempts(20);
        question.setCorrectCount(5);
        question.setMissedCount(15);
        question.setAccuracyPercentage(25.0);
        question.setWrongRatePercentage(75.0);
        question.setPossiblyAmbiguous(true);
        question.setReportedCount(2);
        question.setQuestionLink("/api/instructor/questions/77");
        question.setQuestionText("Explain optimal substructure \u2014 why greedy fails in knapsack?");

        MissedTopicsAnalyticsResponse mt = new MissedTopicsAnalyticsResponse();
        mt.setTotalEvaluatedResponses(20);
        mt.setOverallAccuracyPercentage(30.0);
        mt.setOverallWrongRatePercentage(70.0);
        mt.setAmbiguousQuestionsCount(1);
        mt.setTopMissedTopics(List.of(topic));
        mt.setTopMissedQuestions(List.of(question));
        data.setMissedTopics(mt);
        return data;
    }

    @Test
    void renderCsv_includesBomAllSectionsFormulaEscapingAndCountsRows() {
        PerformanceReportData data = sampleData(2);
        assertEquals(5, data.totalExportedRows());

        byte[] csvBytes = renderer.renderCsv(data);
        String csv = new String(csvBytes, StandardCharsets.UTF_8);

        assertTrue(csv.startsWith("\uFEFFSECTION,KEY,VALUE"));
        assertTrue(csv.contains("COMPLETION_METRICS"));
        assertTrue(csv.contains("40.0")); // 4/10 * 100
        assertTrue(csv.contains("ASSESSMENT_SUMMARY"));
        assertTrue(csv.contains("STUDENT_PERFORMANCE"));
        assertTrue(csv.contains("'=CMD('calc')")); // CSV formula injection neutralized
        assertTrue(csv.contains("\"Algorithms")); // quotes escaped
        assertTrue(csv.contains("MISSED_TOPICS"));
        assertTrue(csv.contains("Dynamic Programming"));
        assertTrue(csv.contains("MISSED_QUESTIONS"));
        assertTrue(csv.contains("YES"));
        assertTrue(csv.contains("PASS"));
        assertTrue(csv.contains("FAIL"));
    }

    @Test
    void renderPdf_generatesMultiPageDocumentWithAllSectionsAndPageNumbers() throws Exception {
        PerformanceReportData data = sampleData(55);
        byte[] pdfBytes = renderer.renderPdf(data);
        assertTrue(pdfBytes.length > 500);

        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            assertTrue(doc.getNumberOfPages() >= 2, "Expected student attempts to paginate onto page 2+");
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("Course Performance Report"));
            assertTrue(text.contains("1. Course Completion & Engagement Metrics"));
            assertTrue(text.contains("2. Assessment Performance Summary"));
            assertTrue(text.contains("3. Student Performance Records"));
            assertTrue(text.contains("4. Commonly Missed Topics & Questions"));
            assertTrue(text.contains("[AMBIGUOUS]"));
            assertTrue(text.contains("Page 1 of " + doc.getNumberOfPages()));
        }

        // Empty sections render graceful placeholder copy
        PerformanceReportData empty = new PerformanceReportData();
        empty.setCourseId(1);
        empty.setCourseTitle("Empty Course");
        empty.setAssessmentType("ALL");
        byte[] emptyPdf = renderer.renderPdf(empty);
        try (PDDocument doc = Loader.loadPDF(emptyPdf)) {
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("No matching quiz or exam attempts found"));
            assertTrue(text.contains("No student performance rows recorded"));
            assertTrue(text.contains("Page 1 of 1"));
        }
    }

    @Test
    void renderCsvAndPdf_handlesNullSectionsBoundaryTruncationFormulaPrefixesAndWinAnsi() throws Exception {
        PerformanceReportData minimal = new PerformanceReportData();
        minimal.setCourseId(7);
        minimal.setCourseTitle("Calculus =100%\u2014Intro\u20B9");
        minimal.setGeneratedByName("Prof. \"Ada\", PhD");
        minimal.setGeneratedAt(null);
        minimal.setAssessmentType("QUIZ");
        minimal.setAssessmentId(9);
        minimal.setStartDate(java.time.LocalDateTime.of(2026, 1, 1, 0, 0));
        minimal.setEndDate(null);
        minimal.setPublishedOnly(true);
        // completionSummary = null, missedTopics = null -> skipped in both CSV and PDF
        minimal.setAssessmentSummaries(List.of(
                new PerformanceReportRenderer.AssessmentSummaryRow(
                        "QUIZ", 9, "+FormulaRow", 2, 45.5, 50.0, 41.0, 50.0, 100.0
                )
        ));
        minimal.setStudentAttempts(List.of(
                new PerformanceReportRenderer.StudentAttemptRow(
                        "QUIZ", 9, "-DashTitle", 11, "@Inject\tName", "s@olp.test",
                        1, 41.0, 50.0, 82.0, true, "GRADED", null
                )
        ));

        assertEquals(2, minimal.totalExportedRows());
        String csv = new String(renderer.renderCsv(minimal), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(csv.contains("METADATA,Course ID,7"));
        assertTrue(csv.contains("METADATA,Assessment ID Filter,9"));
        assertTrue(csv.contains("METADATA,Date Range,2026-01-01 to Present"));
        assertTrue(csv.contains("METADATA,Published Results Only,true"));
        assertTrue(csv.contains("\"Prof. \"\"Ada\"\", PhD\""));
        assertTrue(csv.contains("'+FormulaRow"));
        assertTrue(csv.contains("'-DashTitle"));
        assertTrue(csv.contains("'@Inject\tName"));
        assertTrue(csv.contains("45.5,50.0,41.0,50.0,100.0"));
        assertFalse(csv.contains("COMPLETION_METRICS"));
        assertFalse(csv.contains("MISSED_TOPICS"));

        // EndDate set, startDate null + zero enrolled completion summary
        minimal.setStartDate(null);
        minimal.setEndDate(java.time.LocalDateTime.of(2026, 12, 31, 23, 59));
        minimal.setCompletionSummary(new com.olp.dto.CourseRosterSummaryResponse(7, "Sys", 0, 0, 0, 0, 0.0, 0));
        com.olp.dto.MissedTopicsAnalyticsResponse emptyMt = new com.olp.dto.MissedTopicsAnalyticsResponse();
        emptyMt.setCourseId(7);
        emptyMt.setCourseTitle("Sys");
        emptyMt.setTotalEvaluatedResponses(10L);
        emptyMt.setOverallAccuracyPercentage(50.0);
        emptyMt.setOverallWrongRatePercentage(50.0);
        minimal.setMissedTopics(emptyMt);
        String csvZero = new String(renderer.renderCsv(minimal), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(csvZero.contains("Beginning to 2026-12-31"));
        assertTrue(csvZero.contains("COMPLETION_METRICS,0,0,0.0,0,0,0.0,0"));

        byte[] pdfBytes = renderer.renderPdf(minimal);
        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            String text = new PDFTextStripper().getText(doc);
            assertTrue(text.contains("Calculus =100%-IntroINR"));
            assertTrue(text.contains("Scope: QUIZ (#9)"));
            assertTrue(text.contains("Beginning to 2026-12-31"));
            assertTrue(text.contains("Published Only: Yes"));
            assertTrue(text.contains("Enrolled: 0 | Completed: 0 (0.0%)"));
        }
    }
}
