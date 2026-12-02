package com.olp.service;

import com.olp.dto.AdminDashboardStatsResponse;
import com.olp.dto.InstructorPerformanceResponse;
import com.olp.entity.User;
import com.olp.repository.ContentReportRepository;
import com.olp.repository.ExamAttemptRepository;
import com.olp.service.AdminReportService.GeneratedReport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminReportServiceTest {

    @Mock private AdminService adminService;
    @Mock private ExamAttemptRepository examAttemptRepository;
    @Mock private ContentReportRepository contentReportRepository;
    @Mock private AdminAuditService adminAuditService;

    private AdminReportService service;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new AdminReportService(adminService, examAttemptRepository, contentReportRepository, adminAuditService);
        admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);

        AdminDashboardStatsResponse stats = new AdminDashboardStatsResponse(
                50L, Map.of("student", 40L, "instructor", 9L, "admin", 1L),
                12L, 8L, Map.of("PUBLISHED", 8L, "DRAFT", 4L),
                120L, true, new BigDecimal("25000.00"));
        lenient().when(adminService.getDashboardStats()).thenReturn(stats);
        lenient().when(adminService.getInstructorPerformance("totalEnrollments", "desc")).thenReturn(List.of(
                new InstructorPerformanceResponse(2, "=EvilName", "prof@olp.com", 3L, 2L, 80L, 65.0, 4.7, 15L)
        ));
        lenient().when(examAttemptRepository.count()).thenReturn(95L);
        lenient().when(contentReportRepository.count()).thenReturn(4L);
    }

    @Test
    void exportPlatformReport_Csv_SuccessAndFormulaEscaped() {
        GeneratedReport report = service.exportPlatformReport(admin, "CSV");
        String csv = new String(report.bytes(), StandardCharsets.UTF_8);

        assertTrue(report.fileName().endsWith(".csv"));
        assertTrue(csv.contains("Total Active Users,50"));
        assertTrue(csv.contains("Total Enrollments,120"));
        assertTrue(csv.contains("'=EvilName"));
        verify(adminAuditService).recordLog(eq(admin), eq("PLATFORM_REPORT_EXPORTED"), eq("REPORT"),
                eq("CSV"), anyString(), anyString(), isNull(), anyString(), isNull());
    }

    @Test
    void exportPlatformReport_Pdf_Success() {
        GeneratedReport report = service.exportPlatformReport(admin, "PDF");
        assertTrue(report.fileName().endsWith(".pdf"));
        assertEquals("application/pdf", report.contentType());
        assertTrue(report.bytes().length > 100);
    }

    @Test
    void exportPlatformReport_InvalidFormat_Throws() {
        assertThrows(IllegalArgumentException.class,
                () -> service.exportPlatformReport(admin, "XLSX"));
    }
}
