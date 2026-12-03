package com.olp.service;

import com.olp.dto.ActiveVsDroppedStats;
import com.olp.dto.CourseRosterResponse;
import com.olp.dto.EnrolledStudentResponse;
import com.olp.dto.EnrollmentAnalyticsResponse;
import com.olp.dto.InstructorEnrollmentOverviewResponse;
import com.olp.entity.Course;
import com.olp.entity.CourseInstructor;
import com.olp.entity.CourseStatus;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.EnrollmentRepository;
import com.olp.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InstructorEnrollmentAnalyticsServiceTest {

    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private CourseInstructorRepository courseInstructorRepository;
    @Mock private InstructorRosterService rosterService;
    @Mock private UserRepository userRepository;

    private InstructorEnrollmentAnalyticsService service;
    private User instructor;
    private User outsider;
    private User admin;
    private Course course1;
    private Course course2;

    @BeforeEach
    void setUp() {
        service = new InstructorEnrollmentAnalyticsService(
                enrollmentRepository, courseRepository, courseInstructorRepository, rosterService, userRepository
        );
        instructor = new User("Ada", "ada@olp.test", "hash", "instructor");
        instructor.setId(1);
        outsider = new User("Other", "other@olp.test", "hash", "instructor");
        outsider.setId(2);
        admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(3);

        course1 = new Course(instructor, "Systems", "Desc", CourseStatus.PUBLISHED);
        course1.setId(10);
        course2 = new Course(outsider, "Databases", "Desc", CourseStatus.DRAFT);
        course2.setId(11);
    }

    private EnrolledStudentResponse studentRow(int id, double progress, boolean cert, LocalDateTime enrolledAt, LocalDateTime lastAct) {
        return new EnrolledStudentResponse(id, "S" + id, "s" + id + "@olp.test",
                enrolledAt, progress, 1, 2, lastAct, cert, cert ? "CERT-" + id : null, enrolledAt);
    }

    @Test
    void resolveUserAndAccessGuards_validateAuthMissingAndOwnership() {
        assertThrows(InvalidCredentialsException.class, () -> service.resolveUser(null));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken(instructor, null)));
        when(userRepository.findByEmail("ada@olp.test")).thenReturn(Optional.of(instructor));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken("ada@olp.test", null)));

        assertThrows(IllegalArgumentException.class,
                () -> service.getActiveVsDroppedStats(null, 30, instructor));
        assertThrows(InvalidCredentialsException.class,
                () -> service.getActiveVsDroppedStats(10, 30, null));
        when(courseRepository.findById(999)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> service.getActiveVsDroppedStats(999, 30, instructor));

        when(courseRepository.findById(10)).thenReturn(Optional.of(course1));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(10, 2)).thenReturn(false);
        assertThrows(AccessDeniedException.class,
                () -> service.getActiveVsDroppedStats(10, 30, outsider));
    }

    @Test
    void getCourseEnrollmentAnalytics_computesSummaryRetentionAndDailyWeeklyMonthlyTrends() {
        when(courseRepository.findById(10)).thenReturn(Optional.of(course1));

        LocalDateTime now = LocalDateTime.now();
        when(enrollmentRepository.countByCourseId(10)).thenReturn(4L);
        when(enrollmentRepository.countByCourseIdAndEnrolledAtGreaterThanEqual(eq(10), any()))
                .thenReturn(5L, 2L, 4L);
        when(enrollmentRepository.countByCourseIdAndEnrolledAtBetween(eq(10), any(), any())).thenReturn(4L);

        // 1 completed, 1 active in-progress, 1 dropped in-progress, 1 recent not-started
        List<EnrolledStudentResponse> students = List.of(
                studentRow(1, 100.0, true, now.minusDays(20), now.minusDays(2)),
                studentRow(2, 50.0, false, now.minusDays(10), now.minusDays(1)),
                studentRow(3, 25.0, false, now.minusDays(60), now.minusDays(45)),
                studentRow(4, 0.0, false, now.minusDays(3), now.minusDays(40))
        );
        when(rosterService.getCourseRoster(eq(10), isNull(), eq(0), eq(10000), eq("enrolledAt"), eq("desc"), eq(instructor)))
                .thenReturn(new CourseRosterResponse(10, "Systems", null, students, 0, 10000, 4, 1, true));

        LocalDateTime start = LocalDateTime.of(2026, 11, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2026, 11, 3, 23, 59);
        when(enrollmentRepository.countByCourseIdAndEnrolledAtBefore(10, start)).thenReturn(1L);
        when(enrollmentRepository.findEnrolledAtByCourseIdAndRange(10, start, end))
                .thenReturn(List.of(LocalDateTime.of(2026, 11, 1, 10, 0), LocalDateTime.of(2026, 11, 3, 15, 0)));

        EnrollmentAnalyticsResponse daily = service.getCourseEnrollmentAnalytics(
                10, "DAILY", null, start, end, 30, instructor);

        assertEquals("DAILY", daily.getInterval());
        assertEquals(25.0, daily.getSummary().getGrowthRatePercentage()); // (5-4)/4 * 100
        assertEquals(4, daily.getRetention().getTotalStudents());
        assertEquals(1, daily.getRetention().getCompletedCount());
        assertEquals(1, daily.getRetention().getActiveCount());
        assertEquals(2, daily.getRetention().getDroppedCount());
        assertEquals(1, daily.getRetention().getNotStartedCount());
        assertEquals(25.0, daily.getRetention().getCompletionRate());
        assertEquals(3, daily.getTrend().size());
        assertEquals(2L, daily.getTrend().get(0).getCumulativeCount());
        assertEquals(3L, daily.getTrend().get(2).getCumulativeCount());

        // Weekly & monthly intervals
        LocalDateTime monthStart = LocalDateTime.of(2026, 10, 1, 0, 0);
        when(enrollmentRepository.countByCourseIdAndEnrolledAtBefore(10, monthStart)).thenReturn(0L);
        when(enrollmentRepository.findEnrolledAtByCourseIdAndRange(10, monthStart, end))
                .thenReturn(List.of(LocalDateTime.of(2026, 10, 15, 9, 0)));
        EnrollmentAnalyticsResponse weekly = service.getCourseEnrollmentAnalytics(
                10, "weekly", null, monthStart, end, null, instructor);
        assertEquals("WEEKLY", weekly.getInterval());
        assertTrue(weekly.getTrend().get(0).getLabel().startsWith("Week of "));

        EnrollmentAnalyticsResponse monthly = service.getCourseEnrollmentAnalytics(
                10, "monthly", null, monthStart, end, null, instructor);
        assertEquals("MONTHLY", monthly.getInterval());
        assertEquals(2, monthly.getTrend().size());
    }

    @Test
    void getInstructorOverview_handlesEmptyOwnedAndCoInstructedCoursesAndAdminScope() {
        assertThrows(InvalidCredentialsException.class,
                () -> service.getInstructorOverview("DAILY", 7, null, null, null));

        when(courseRepository.findByInstructorId(1)).thenReturn(List.of());
        when(courseInstructorRepository.findByInstructorId(1)).thenReturn(List.of());
        InstructorEnrollmentOverviewResponse empty = service.getInstructorOverview("DAILY", 7, null, null, instructor);
        assertEquals(0, empty.getTotalCourses());
        assertEquals(0L, empty.getTotalEnrollments());

        CourseInstructor ci = new CourseInstructor();
        ci.setCourse(course2);
        when(courseRepository.findByInstructorId(1)).thenReturn(List.of(course1));
        when(courseInstructorRepository.findByInstructorId(1)).thenReturn(List.of(ci));
        when(enrollmentRepository.countByCourseId(10)).thenReturn(3L);
        when(enrollmentRepository.countByCourseId(11)).thenReturn(1L);
        when(rosterService.getCourseRoster(anyInt(), isNull(), eq(0), eq(10000), eq("enrolledAt"), eq("desc"), eq(instructor)))
                .thenReturn(new CourseRosterResponse(10, "Systems", null, List.of(), 0, 10000, 0, 0, true));
        when(enrollmentRepository.findEnrolledAtByCourseIdsAndRange(any(), any(), any())).thenReturn(List.of());

        InstructorEnrollmentOverviewResponse overview =
                service.getInstructorOverview(null, 7, null, null, instructor);
        assertEquals(2, overview.getTotalCourses());
        assertEquals(4L, overview.getTotalEnrollments());
        assertEquals(7, overview.getOverallTrend().size());
        assertEquals(3L, overview.getCourseBreakdown().get(0).getTotalEnrollments());

        when(courseRepository.findAll()).thenReturn(List.of(course1));
        when(rosterService.getCourseRoster(eq(10), isNull(), eq(0), eq(10000), eq("enrolledAt"), eq("desc"), eq(admin)))
                .thenReturn(new CourseRosterResponse(10, "Systems", null, List.of(), 0, 10000, 0, 0, true));
        assertEquals(1, service.getInstructorOverview("MONTHLY", 30, null, null, admin).getTotalCourses());
    }
}
