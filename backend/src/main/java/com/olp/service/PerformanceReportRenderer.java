package com.olp.service;

import com.olp.dto.CourseRosterSummaryResponse;
import com.olp.dto.MissedQuestionMetricDto;
import com.olp.dto.MissedTopicMetricDto;
import com.olp.dto.MissedTopicsAnalyticsResponse;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Renders instructor performance reports (FR-I44, FR-I45, FR-I46 data) into
 * RFC 4180 CSV (with formula-injection protection) and multi-page PDF via Apache PDFBox 3.x (Step 60 / FR-I47).
 */
@Component
public class PerformanceReportRenderer {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public static class AssessmentSummaryRow {
        private final String assessmentType;
        private final Integer assessmentId;
        private final String title;
        private final int attemptCount;
        private final double averageMarks;
        private final double highestMarks;
        private final double lowestMarks;
        private final double maxMarks;
        private final double passRatePercentage;

        public AssessmentSummaryRow(
                String assessmentType,
                Integer assessmentId,
                String title,
                int attemptCount,
                double averageMarks,
                double highestMarks,
                double lowestMarks,
                double maxMarks,
                double passRatePercentage) {
            this.assessmentType = assessmentType;
            this.assessmentId = assessmentId;
            this.title = title;
            this.attemptCount = attemptCount;
            this.averageMarks = averageMarks;
            this.highestMarks = highestMarks;
            this.lowestMarks = lowestMarks;
            this.maxMarks = maxMarks;
            this.passRatePercentage = passRatePercentage;
        }

        public String getAssessmentType() { return assessmentType; }
        public Integer getAssessmentId() { return assessmentId; }
        public String getTitle() { return title; }
        public int getAttemptCount() { return attemptCount; }
        public double getAverageMarks() { return averageMarks; }
        public double getHighestMarks() { return highestMarks; }
        public double getLowestMarks() { return lowestMarks; }
        public double getMaxMarks() { return maxMarks; }
        public double getPassRatePercentage() { return passRatePercentage; }
    }

    public static class StudentAttemptRow {
        private final String assessmentType;
        private final Integer assessmentId;
        private final String assessmentTitle;
        private final Integer studentId;
        private final String studentName;
        private final String studentEmail;
        private final int attemptNumber;
        private final double obtainedMarks;
        private final double maxMarks;
        private final double percentage;
        private final boolean passed;
        private final String status;
        private final LocalDateTime submittedAt;

        public StudentAttemptRow(
                String assessmentType,
                Integer assessmentId,
                String assessmentTitle,
                Integer studentId,
                String studentName,
                String studentEmail,
                int attemptNumber,
                double obtainedMarks,
                double maxMarks,
                double percentage,
                boolean passed,
                String status,
                LocalDateTime submittedAt) {
            this.assessmentType = assessmentType;
            this.assessmentId = assessmentId;
            this.assessmentTitle = assessmentTitle;
            this.studentId = studentId;
            this.studentName = studentName;
            this.studentEmail = studentEmail;
            this.attemptNumber = attemptNumber;
            this.obtainedMarks = obtainedMarks;
            this.maxMarks = maxMarks;
            this.percentage = percentage;
            this.passed = passed;
            this.status = status;
            this.submittedAt = submittedAt;
        }

        public String getAssessmentType() { return assessmentType; }
        public Integer getAssessmentId() { return assessmentId; }
        public String getAssessmentTitle() { return assessmentTitle; }
        public Integer getStudentId() { return studentId; }
        public String getStudentName() { return studentName; }
        public String getStudentEmail() { return studentEmail; }
        public int getAttemptNumber() { return attemptNumber; }
        public double getObtainedMarks() { return obtainedMarks; }
        public double getMaxMarks() { return maxMarks; }
        public double getPercentage() { return percentage; }
        public boolean isPassed() { return passed; }
        public String getStatus() { return status; }
        public LocalDateTime getSubmittedAt() { return submittedAt; }
    }

    public static class PerformanceReportData {
        private Integer courseId;
        private String courseTitle;
        private String generatedByName;
        private LocalDateTime generatedAt;
        private String assessmentType;
        private Integer assessmentId;
        private LocalDateTime startDate;
        private LocalDateTime endDate;
        private boolean publishedOnly;
        private CourseRosterSummaryResponse completionSummary;
        private List<AssessmentSummaryRow> assessmentSummaries = new ArrayList<>();
        private List<StudentAttemptRow> studentAttempts = new ArrayList<>();
        private MissedTopicsAnalyticsResponse missedTopics;

        public Integer getCourseId() { return courseId; }
        public void setCourseId(Integer courseId) { this.courseId = courseId; }
        public String getCourseTitle() { return courseTitle; }
        public void setCourseTitle(String courseTitle) { this.courseTitle = courseTitle; }
        public String getGeneratedByName() { return generatedByName; }
        public void setGeneratedByName(String generatedByName) { this.generatedByName = generatedByName; }
        public LocalDateTime getGeneratedAt() { return generatedAt; }
        public void setGeneratedAt(LocalDateTime generatedAt) { this.generatedAt = generatedAt; }
        public String getAssessmentType() { return assessmentType; }
        public void setAssessmentType(String assessmentType) { this.assessmentType = assessmentType; }
        public Integer getAssessmentId() { return assessmentId; }
        public void setAssessmentId(Integer assessmentId) { this.assessmentId = assessmentId; }
        public LocalDateTime getStartDate() { return startDate; }
        public void setStartDate(LocalDateTime startDate) { this.startDate = startDate; }
        public LocalDateTime getEndDate() { return endDate; }
        public void setEndDate(LocalDateTime endDate) { this.endDate = endDate; }
        public boolean isPublishedOnly() { return publishedOnly; }
        public void setPublishedOnly(boolean publishedOnly) { this.publishedOnly = publishedOnly; }
        public CourseRosterSummaryResponse getCompletionSummary() { return completionSummary; }
        public void setCompletionSummary(CourseRosterSummaryResponse completionSummary) { this.completionSummary = completionSummary; }
        public List<AssessmentSummaryRow> getAssessmentSummaries() { return assessmentSummaries; }
        public void setAssessmentSummaries(List<AssessmentSummaryRow> assessmentSummaries) { this.assessmentSummaries = assessmentSummaries; }
        public List<StudentAttemptRow> getStudentAttempts() { return studentAttempts; }
        public void setStudentAttempts(List<StudentAttemptRow> studentAttempts) { this.studentAttempts = studentAttempts; }
        public MissedTopicsAnalyticsResponse getMissedTopics() { return missedTopics; }
        public void setMissedTopics(MissedTopicsAnalyticsResponse missedTopics) { this.missedTopics = missedTopics; }

        public int totalExportedRows() {
            int count = studentAttempts.size() + assessmentSummaries.size();
            if (missedTopics != null) {
                count += missedTopics.getTopMissedTopics().size() + missedTopics.getTopMissedQuestions().size();
            }
            return count;
        }
    }

    /**
     * Generates a UTF-8 CSV report covering course metadata, FR-I45 completion summary,
     * FR-I44 assessment aggregates & student attempts, and FR-I46 commonly missed topics/questions.
     */
    public byte[] renderCsv(PerformanceReportData data) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // UTF-8 BOM for Excel compatibility

        // Report Metadata Header
        appendCsvRow(sb, "SECTION", "KEY", "VALUE");
        appendCsvRow(sb, "METADATA", "Course ID", String.valueOf(data.getCourseId()));
        appendCsvRow(sb, "METADATA", "Course Title", data.getCourseTitle());
        appendCsvRow(sb, "METADATA", "Generated By", data.getGeneratedByName());
        appendCsvRow(sb, "METADATA", "Generated At", formatTs(data.getGeneratedAt()));
        appendCsvRow(sb, "METADATA", "Assessment Scope", data.getAssessmentType());
        appendCsvRow(sb, "METADATA", "Assessment ID Filter", data.getAssessmentId() != null ? String.valueOf(data.getAssessmentId()) : "ALL");
        appendCsvRow(sb, "METADATA", "Date Range", formatRange(data.getStartDate(), data.getEndDate()));
        appendCsvRow(sb, "METADATA", "Published Results Only", String.valueOf(data.isPublishedOnly()));
        sb.append('\n');

        // Section 1: FR-I45 Course Completion & Engagement Summary
        if (data.getCompletionSummary() != null) {
            CourseRosterSummaryResponse cs = data.getCompletionSummary();
            double completionRate = cs.getTotalEnrolled() > 0
                    ? Math.round((cs.getCompletedCount() * 100.0 / cs.getTotalEnrolled()) * 10.0) / 10.0
                    : 0.0;
            appendCsvRow(sb, "COMPLETION_METRICS", "Total Enrolled", "Completed Students", "Completion Rate (%)",
                    "In Progress", "Not Started", "Average Progress (%)", "Active Last 30 Days");
            appendCsvRow(sb, "COMPLETION_METRICS",
                    String.valueOf(cs.getTotalEnrolled()),
                    String.valueOf(cs.getCompletedCount()),
                    String.valueOf(completionRate),
                    String.valueOf(cs.getInProgressCount()),
                    String.valueOf(cs.getNotStartedCount()),
                    String.valueOf(cs.getAverageProgressPercentage()),
                    String.valueOf(cs.getActiveLast30DaysCount()));
            sb.append('\n');
        }

        // Section 2: FR-I44 Aggregate Assessment Performance
        appendCsvRow(sb, "ASSESSMENT_SUMMARY", "Assessment Type", "Assessment ID", "Title",
                "Attempts", "Average Marks", "Highest Marks", "Lowest Marks", "Max Marks", "Pass Rate (%)");
        for (AssessmentSummaryRow row : data.getAssessmentSummaries()) {
            appendCsvRow(sb, "ASSESSMENT_SUMMARY",
                    row.getAssessmentType(),
                    String.valueOf(row.getAssessmentId()),
                    row.getTitle(),
                    String.valueOf(row.getAttemptCount()),
                    formatNum(row.getAverageMarks()),
                    formatNum(row.getHighestMarks()),
                    formatNum(row.getLowestMarks()),
                    formatNum(row.getMaxMarks()),
                    formatNum(row.getPassRatePercentage()));
        }
        sb.append('\n');

        // Section 3: FR-I44 Individual Student Performance Rows
        appendCsvRow(sb, "STUDENT_PERFORMANCE", "Assessment Type", "Assessment ID", "Assessment Title",
                "Student ID", "Student Name", "Student Email", "Attempt #",
                "Obtained Marks", "Max Marks", "Percentage (%)", "Passed", "Status", "Submitted At");
        for (StudentAttemptRow row : data.getStudentAttempts()) {
            appendCsvRow(sb, "STUDENT_PERFORMANCE",
                    row.getAssessmentType(),
                    String.valueOf(row.getAssessmentId()),
                    row.getAssessmentTitle(),
                    String.valueOf(row.getStudentId()),
                    row.getStudentName(),
                    row.getStudentEmail(),
                    String.valueOf(row.getAttemptNumber()),
                    formatNum(row.getObtainedMarks()),
                    formatNum(row.getMaxMarks()),
                    formatNum(row.getPercentage()),
                    row.isPassed() ? "PASS" : "FAIL",
                    row.getStatus(),
                    formatTs(row.getSubmittedAt()));
        }
        sb.append('\n');

        // Section 4: FR-I46 Commonly Missed Topics & Flagged Questions
        if (data.getMissedTopics() != null) {
            appendCsvRow(sb, "MISSED_TOPICS", "Topic", "Question Count", "Total Attempts",
                    "Correct Count", "Missed Count", "Accuracy (%)", "Wrong Rate (%)",
                    "Ambiguous Questions", "Severity");
            for (MissedTopicMetricDto topic : data.getMissedTopics().getTopMissedTopics()) {
                appendCsvRow(sb, "MISSED_TOPICS",
                        topic.getTopic(),
                        String.valueOf(topic.getQuestionCount()),
                        String.valueOf(topic.getTotalAttempts()),
                        String.valueOf(topic.getCorrectCount()),
                        String.valueOf(topic.getMissedCount()),
                        formatNum(topic.getAccuracyPercentage()),
                        formatNum(topic.getWrongRatePercentage()),
                        String.valueOf(topic.getAmbiguousQuestionCount()),
                        topic.getSeverity());
            }
            sb.append('\n');

            appendCsvRow(sb, "MISSED_QUESTIONS", "Question ID", "Topic", "Difficulty", "Scope",
                    "Total Attempts", "Correct", "Missed", "Accuracy (%)", "Wrong Rate (%)",
                    "Possibly Ambiguous", "Reported Count", "Question Link", "Question Text");
            for (MissedQuestionMetricDto q : data.getMissedTopics().getTopMissedQuestions()) {
                appendCsvRow(sb, "MISSED_QUESTIONS",
                        String.valueOf(q.getQuestionId()),
                        q.getTopic(),
                        q.getDifficulty() != null ? q.getDifficulty() : "",
                        q.getAssessmentScope(),
                        String.valueOf(q.getTotalAttempts()),
                        String.valueOf(q.getCorrectCount()),
                        String.valueOf(q.getMissedCount()),
                        formatNum(q.getAccuracyPercentage()),
                        formatNum(q.getWrongRatePercentage()),
                        q.isPossiblyAmbiguous() ? "YES" : "NO",
                        String.valueOf(q.getReportedCount()),
                        q.getQuestionLink(),
                        q.getQuestionText());
            }
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Generates a formatted multi-page PDF report using Apache PDFBox 3.0.3.
     */
    public byte[] renderPdf(PerformanceReportData data) {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            PDType1Font fontRegular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDType1Font fontBold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

            PdfPageWriter writer = new PdfPageWriter(document, fontRegular, fontBold);

            // Title & Metadata
            writer.writeHeading("Course Performance Report");
            writer.writeLine("Course: " + safeText(data.getCourseTitle()) + " (ID: " + data.getCourseId() + ")", true);
            writer.writeLine("Generated By: " + safeText(data.getGeneratedByName())
                    + "   |   Generated At: " + formatTs(data.getGeneratedAt()), false);
            writer.writeLine("Scope: " + safeText(data.getAssessmentType())
                    + (data.getAssessmentId() != null ? " (#" + data.getAssessmentId() + ")" : "")
                    + "   |   Date Range: " + formatRange(data.getStartDate(), data.getEndDate())
                    + "   |   Published Only: " + (data.isPublishedOnly() ? "Yes" : "No"), false);
            writer.writeDivider();

            // Section 1: FR-I45 Completion & Engagement Summary
            if (data.getCompletionSummary() != null) {
                CourseRosterSummaryResponse cs = data.getCompletionSummary();
                double completionRate = cs.getTotalEnrolled() > 0
                        ? Math.round((cs.getCompletedCount() * 100.0 / cs.getTotalEnrolled()) * 10.0) / 10.0
                        : 0.0;
                writer.writeSubHeading("1. Course Completion & Engagement Metrics (FR-I45)");
                writer.writeLine(String.format(Locale.ROOT,
                        "Enrolled: %d  |  Completed: %d (%.1f%%)  |  In Progress: %d  |  Not Started: %d",
                        cs.getTotalEnrolled(), cs.getCompletedCount(), completionRate,
                        cs.getInProgressCount(), cs.getNotStartedCount()), false);
                writer.writeLine(String.format(Locale.ROOT,
                        "Average Progress: %.1f%%  |  Active (Last 30 Days): %d",
                        cs.getAverageProgressPercentage(), cs.getActiveLast30DaysCount()), false);
                writer.addSpacer();
            }

            // Section 2: FR-I44 Assessment Aggregates
            writer.writeSubHeading("2. Assessment Performance Summary (FR-I44)");
            if (data.getAssessmentSummaries().isEmpty()) {
                writer.writeLine("No matching quiz or exam attempts found for the selected filters.", false);
            } else {
                writer.writeLine("Type  | Assessment                        | Att | Avg/Max       | High  | Low   | Pass%", true);
                for (AssessmentSummaryRow row : data.getAssessmentSummaries()) {
                    writer.writeLine(String.format(Locale.ROOT,
                            "%-5s | %-33s | %3d | %5.1f / %-5.1f | %5.1f | %5.1f | %5.1f%%",
                            truncate(row.getAssessmentType(), 5),
                            truncate(row.getTitle(), 33),
                            row.getAttemptCount(),
                            row.getAverageMarks(),
                            row.getMaxMarks(),
                            row.getHighestMarks(),
                            row.getLowestMarks(),
                            row.getPassRatePercentage()), false);
                }
            }
            writer.addSpacer();

            // Section 3: FR-I44 Student Attempt Breakdown
            writer.writeSubHeading("3. Student Performance Records (FR-I44)");
            if (data.getStudentAttempts().isEmpty()) {
                writer.writeLine("No student performance rows recorded in this range.", false);
            } else {
                writer.writeLine("Student                    | Assessment                | # | Score         | Pct    | Result", true);
                for (StudentAttemptRow row : data.getStudentAttempts()) {
                    writer.writeLine(String.format(Locale.ROOT,
                            "%-26s | %-25s | %1d | %5.1f / %-5.1f | %5.1f%% | %s",
                            truncate(row.getStudentName(), 26),
                            truncate(row.getAssessmentTitle(), 25),
                            row.getAttemptNumber(),
                            row.getObtainedMarks(),
                            row.getMaxMarks(),
                            row.getPercentage(),
                            row.isPassed() ? "PASS" : "FAIL"), false);
                }
            }
            writer.addSpacer();

            // Section 4: FR-I46 Commonly Missed Topics & Ambiguous Questions
            if (data.getMissedTopics() != null) {
                MissedTopicsAnalyticsResponse mt = data.getMissedTopics();
                writer.writeSubHeading("4. Commonly Missed Topics & Questions (FR-I46)");
                writer.writeLine(String.format(Locale.ROOT,
                        "Evaluated Responses: %d  |  Cohort Accuracy: %.1f%%  |  Wrong Rate: %.1f%%  |  Flagged Ambiguous: %d",
                        mt.getTotalEvaluatedResponses(), mt.getOverallAccuracyPercentage(),
                        mt.getOverallWrongRatePercentage(), mt.getAmbiguousQuestionsCount()), false);

                if (!mt.getTopMissedTopics().isEmpty()) {
                    writer.writeLine("Top Missed Topics:", true);
                    for (MissedTopicMetricDto topic : mt.getTopMissedTopics()) {
                        writer.writeLine(String.format(Locale.ROOT,
                                "- %-28s | Wrong: %5.1f%% | Acc: %5.1f%% | Attempts: %4d | Severity: %s",
                                truncate(topic.getTopic(), 28),
                                topic.getWrongRatePercentage(),
                                topic.getAccuracyPercentage(),
                                topic.getTotalAttempts(),
                                safeText(topic.getSeverity())), false);
                    }
                }
                if (!mt.getTopMissedQuestions().isEmpty()) {
                    writer.writeLine("Top Missed Questions:", true);
                    for (MissedQuestionMetricDto q : mt.getTopMissedQuestions()) {
                        String flag = q.isPossiblyAmbiguous() ? " [AMBIGUOUS]" : "";
                        writer.writeLine(String.format(Locale.ROOT,
                                "- Q#%d [%s] Wrong: %.1f%% (Acc: %.1f%%, n=%d)%s - %s",
                                q.getQuestionId(),
                                truncate(q.getTopic(), 16),
                                q.getWrongRatePercentage(),
                                q.getAccuracyPercentage(),
                                q.getTotalAttempts(),
                                flag,
                                truncate(q.getQuestionText(), 48)), false);
                    }
                }
            }

            writer.closeWithPageNumbers();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to render PDF performance report: " + e.getMessage(), e);
        }
    }

    // =========================================================================
    // CSV Helpers
    // =========================================================================

    private static void appendCsvRow(StringBuilder sb, String... fields) {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCsv(fields[i]));
        }
        sb.append('\n');
    }

    private static String escapeCsv(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw;
        // Guard against spreadsheet formula injection (CWE-1236)
        if (!value.isEmpty()) {
            char first = value.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                value = "'" + value;
            }
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r");
        if (needsQuotes) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static String formatTs(LocalDateTime ts) {
        return ts != null ? ts.format(TS_FMT) : "";
    }

    private static String formatRange(LocalDateTime start, LocalDateTime end) {
        if (start == null && end == null) {
            return "All Time";
        }
        String s = start != null ? start.toLocalDate().toString() : "Beginning";
        String e = end != null ? end.toLocalDate().toString() : "Present";
        return s + " to " + e;
    }

    private static String formatNum(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String truncate(String text, int maxLen) {
        String clean = safeText(text);
        if (clean.length() <= maxLen) {
            return clean;
        }
        return maxLen > 3 ? clean.substring(0, maxLen - 3) + "..." : clean.substring(0, maxLen);
    }

    /**
     * Strips/replaces characters outside WinAnsiEncoding so PDFBox Type1 fonts never fail.
     */
    private static String safeText(String input) {
        if (input == null) {
            return "";
        }
        String normalized = input
                .replace('\r', ' ')
                .replace('\n', ' ')
                .replace('\t', ' ')
                .replace('\u2014', '-')
                .replace('\u2013', '-')
                .replace('\u2018', '\'')
                .replace('\u2019', '\'')
                .replace('\u201C', '"')
                .replace('\u201D', '"')
                .replace("\u20B9", "INR ");
        StringBuilder sb = new StringBuilder(normalized.length());
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (c >= 32 && c <= 126) {
                sb.append(c);
            } else {
                sb.append(' ');
            }
        }
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    private static final class PdfPageWriter {
        private static final float MARGIN = 44f;
        private static final float BOTTOM_MARGIN = 52f;
        private static final float LEADING = 14f;

        private final PDDocument document;
        private final PDType1Font regular;
        private final PDType1Font bold;
        private PDPageContentStream currentStream;
        private float currentY;

        private PdfPageWriter(PDDocument document, PDType1Font regular, PDType1Font bold) throws IOException {
            this.document = document;
            this.regular = regular;
            this.bold = bold;
            newPage();
        }

        private void newPage() throws IOException {
            if (currentStream != null) {
                currentStream.close();
            }
            PDPage page = new PDPage(PDRectangle.LETTER);
            document.addPage(page);
            currentStream = new PDPageContentStream(document, page);
            currentY = page.getMediaBox().getHeight() - MARGIN;
        }

        private void ensureSpace(float requiredHeight) throws IOException {
            if (currentY - requiredHeight < BOTTOM_MARGIN) {
                newPage();
            }
        }

        private void writeHeading(String text) throws IOException {
            ensureSpace(24f);
            currentStream.beginText();
            currentStream.setFont(bold, 16);
            currentStream.newLineAtOffset(MARGIN, currentY);
            currentStream.showText(safeText(text));
            currentStream.endText();
            currentY -= 22f;
        }

        private void writeSubHeading(String text) throws IOException {
            ensureSpace(20f);
            currentStream.beginText();
            currentStream.setFont(bold, 11);
            currentStream.newLineAtOffset(MARGIN, currentY);
            currentStream.showText(safeText(text));
            currentStream.endText();
            currentY -= 16f;
        }

        private void writeLine(String text, boolean isBold) throws IOException {
            String clean = safeText(text);
            int maxChars = 98;
            int offset = 0;
            if (clean.isEmpty()) {
                currentY -= LEADING;
                return;
            }
            while (offset < clean.length()) {
                int end = Math.min(clean.length(), offset + maxChars);
                String chunk = clean.substring(offset, end);
                ensureSpace(LEADING);
                currentStream.beginText();
                currentStream.setFont(isBold ? bold : regular, 8.5f);
                currentStream.newLineAtOffset(MARGIN, currentY);
                currentStream.showText(chunk);
                currentStream.endText();
                currentY -= LEADING;
                offset = end;
            }
        }

        private void writeDivider() throws IOException {
            ensureSpace(12f);
            currentStream.moveTo(MARGIN, currentY + 4f);
            currentStream.lineTo(PDRectangle.LETTER.getWidth() - MARGIN, currentY + 4f);
            currentStream.stroke();
            currentY -= 10f;
        }

        private void addSpacer() throws IOException {
            currentY -= 8f;
        }

        private void closeWithPageNumbers() throws IOException {
            if (currentStream != null) {
                currentStream.close();
                currentStream = null;
            }
            int totalPages = document.getNumberOfPages();
            for (int i = 0; i < totalPages; i++) {
                PDPage page = document.getPage(i);
                try (PDPageContentStream footer = new PDPageContentStream(
                        document, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                    footer.beginText();
                    footer.setFont(regular, 8);
                    footer.newLineAtOffset(MARGIN, 28f);
                    footer.showText("Focotech Online Learning Platform - Performance Report   |   Page "
                            + (i + 1) + " of " + totalPages);
                    footer.endText();
                }
            }
        }
    }
}
