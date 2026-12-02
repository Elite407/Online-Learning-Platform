package com.olp.service;

import com.olp.dto.AdminDashboardStatsResponse;
import com.olp.dto.InstructorPerformanceResponse;
import com.olp.entity.User;
import com.olp.repository.ContentReportRepository;
import com.olp.repository.ExamAttemptRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * ADM-028 (FR-A21): Generates and exports platform usage, engagement, and growth reports
 * in RFC 4180 CSV (with formula-injection protection) and PDF formats via Apache PDFBox.
 */
@Service
public class AdminReportService {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final AdminService adminService;
    private final ExamAttemptRepository examAttemptRepository;
    private final ContentReportRepository contentReportRepository;
    private final AdminAuditService adminAuditService;

    @Autowired
    public AdminReportService(
            AdminService adminService,
            @Autowired(required = false) ExamAttemptRepository examAttemptRepository,
            @Autowired(required = false) ContentReportRepository contentReportRepository,
            @Autowired(required = false) AdminAuditService adminAuditService) {
        this.adminService = adminService;
        this.examAttemptRepository = examAttemptRepository;
        this.contentReportRepository = contentReportRepository;
        this.adminAuditService = adminAuditService;
    }

    public record GeneratedReport(byte[] bytes, String contentType, String fileName) {}

    @Transactional(readOnly = true)
    public GeneratedReport exportPlatformReport(User admin, String format) {
        String normalizedFormat = (format != null && !format.isBlank())
                ? format.trim().toUpperCase(Locale.ROOT)
                : "CSV";
        if (!"CSV".equals(normalizedFormat) && !"PDF".equals(normalizedFormat)) {
            throw new IllegalArgumentException("Unsupported report format '" + format + "'. Use CSV or PDF.");
        }

        AdminDashboardStatsResponse stats = adminService.getDashboardStats();
        List<InstructorPerformanceResponse> instructors = adminService.getInstructorPerformance("totalEnrollments", "desc");
        long totalExamAttempts = examAttemptRepository != null ? examAttemptRepository.count() : 0L;
        long totalModerationReports = contentReportRepository != null ? contentReportRepository.count() : 0L;

        byte[] payload = "CSV".equals(normalizedFormat)
                ? renderCsv(stats, instructors, totalExamAttempts, totalModerationReports)
                : renderPdf(stats, instructors, totalExamAttempts, totalModerationReports);

        String contentType = "CSV".equals(normalizedFormat) ? "text/csv; charset=UTF-8" : "application/pdf";
        String ext = normalizedFormat.toLowerCase(Locale.ROOT);
        String fileName = "platform-analytics-report-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + "." + ext;

        if (adminAuditService != null) {
            adminAuditService.recordLog(admin, "PLATFORM_REPORT_EXPORTED", "REPORT", normalizedFormat,
                    fileName, "Exported platform usage, engagement & growth report (" + normalizedFormat + ")",
                    null, fileName, null);
        }

        return new GeneratedReport(payload, contentType, fileName);
    }

    private byte[] renderCsv(AdminDashboardStatsResponse stats, List<InstructorPerformanceResponse> instructors,
                             long totalExamAttempts, long totalModerationReports) {
        StringBuilder sb = new StringBuilder();
        sb.append("Section,Metric,Value\r\n");
        sb.append(csvRow("Platform Overview", "Generated At", LocalDateTime.now().format(TS_FMT)));
        sb.append(csvRow("Platform Overview", "Total Active Users", String.valueOf(stats.getTotalUsers())));
        sb.append(csvRow("Platform Overview", "Total Courses", String.valueOf(stats.getTotalCourses())));
        sb.append(csvRow("Platform Overview", "Active Published Courses", String.valueOf(stats.getActiveCourses())));
        sb.append(csvRow("Engagement", "Total Enrollments", String.valueOf(stats.getTotalEnrollments())));
        sb.append(csvRow("Engagement", "Total Exam Attempts", String.valueOf(totalExamAttempts)));
        sb.append(csvRow("Governance", "Total Content Moderation Reports", String.valueOf(totalModerationReports)));
        sb.append(csvRow("Revenue", "Revenue Available", String.valueOf(stats.isRevenueAvailable())));
        sb.append(csvRow("Revenue", "Total Revenue", stats.getTotalRevenue() != null ? stats.getTotalRevenue().toPlainString() : "0.00"));

        if (stats.getUsersByRole() != null) {
            for (Map.Entry<String, Long> e : stats.getUsersByRole().entrySet()) {
                sb.append(csvRow("Users By Role", e.getKey(), String.valueOf(e.getValue())));
            }
        }
        if (stats.getCoursesByStatus() != null) {
            for (Map.Entry<String, Long> e : stats.getCoursesByStatus().entrySet()) {
                sb.append(csvRow("Courses By Status", e.getKey(), String.valueOf(e.getValue())));
            }
        }

        sb.append("\r\nInstructor ID,Instructor Name,Email,Total Courses,Published Courses,Enrollments,Completion Rate %,Avg Rating\r\n");
        for (InstructorPerformanceResponse inst : instructors) {
            sb.append(csvRow(
                    String.valueOf(inst.getInstructorId()),
                    inst.getInstructorName(),
                    inst.getInstructorEmail(),
                    String.valueOf(inst.getTotalCourses()),
                    String.valueOf(inst.getPublishedCourses()),
                    String.valueOf(inst.getTotalEnrollments()),
                    inst.getCompletionRate() != null ? String.valueOf(inst.getCompletionRate()) : "N/A",
                    inst.getAverageRating() != null ? String.valueOf(inst.getAverageRating()) : "N/A"
            ));
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private byte[] renderPdf(AdminDashboardStatsResponse stats, List<InstructorPerformanceResponse> instructors,
                             long totalExamAttempts, long totalModerationReports) {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);

            PDType1Font boldFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font regularFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

            List<String> lines = new ArrayList<>();
            lines.add("Generated: " + LocalDateTime.now().format(TS_FMT));
            lines.add("Total Active Users: " + stats.getTotalUsers());
            lines.add("Total Courses: " + stats.getTotalCourses() + " (Published: " + stats.getActiveCourses() + ")");
            lines.add("Total Enrollments: " + stats.getTotalEnrollments());
            lines.add("Total Exam Attempts: " + totalExamAttempts);
            lines.add("Total Moderation Reports: " + totalModerationReports);
            lines.add("Total Revenue: " + (stats.getTotalRevenue() != null ? stats.getTotalRevenue().toPlainString() : "N/A"));
            lines.add(" ");
            lines.add("Instructor Performance Summary:");
            for (InstructorPerformanceResponse inst : instructors) {
                lines.add(String.format("- %s (%s): courses=%d, enrollments=%d, rating=%s",
                        safePdfText(inst.getInstructorName()),
                        safePdfText(inst.getInstructorEmail()),
                        inst.getTotalCourses(),
                        inst.getTotalEnrollments(),
                        inst.getAverageRating() != null ? inst.getAverageRating() : "N/A"));
            }

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(boldFont, 14);
                cs.newLineAtOffset(50, 780);
                cs.showText("Online Learning Platform - Admin Analytics Report");
                cs.setFont(regularFont, 10);
                float yOffset = -24;
                for (String line : lines) {
                    cs.newLineAtOffset(0, yOffset);
                    yOffset = -15;
                    cs.showText(safePdfText(line));
                }
                cs.endText();
            }

            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate PDF report: " + e.getMessage(), e);
        }
    }

    private String csvRow(String... cols) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cols.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(escapeCsv(cols[i]));
        }
        sb.append("\r\n");
        return sb.toString();
    }

    /** RFC 4180 CSV escaping with spreadsheet formula-injection protection. */
    private String escapeCsv(String raw) {
        if (raw == null) return "";
        String val = raw;
        if (!val.isEmpty() && (val.charAt(0) == '=' || val.charAt(0) == '+' || val.charAt(0) == '-' || val.charAt(0) == '@')) {
            val = "'" + val;
        }
        if (val.contains(",") || val.contains("\"") || val.contains("\n") || val.contains("\r")) {
            return "\"" + val.replace("\"", "\"\"") + "\"";
        }
        return val;
    }

    private String safePdfText(String text) {
        if (text == null) return "";
        return text.replaceAll("[^\\x20-\\x7E]", "?");
    }
}
