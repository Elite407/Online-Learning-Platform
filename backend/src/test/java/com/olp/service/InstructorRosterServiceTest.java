package com.olp.service;

import com.olp.dto.CourseRosterResponse;
import com.olp.dto.CourseRosterSummaryResponse;
import com.olp.entity.Certificate;
import com.olp.entity.Course;
import com.olp.entity.Enrollment;
import com.olp.entity.Lecture;
import com.olp.entity.Lesson;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CertificateRepository;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.EnrollmentRepository;
import com.olp.repository.LectureProgressRepository;
import com.olp.repository.LectureRepository;
import com.olp.repository.LessonProgressRepository;
import com.olp.repository.LessonRepository;
import com.olp.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InstructorRosterServiceTest {

    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private CourseInstructorRepository courseInstructorRepository;
    @Mock private LessonRepository lessonRepository;
    @Mock private LessonProgressRepository lessonProgressRepository;
    @Mock private LectureRepository lectureRepository;
    @Mock private LectureProgressRepository lectureProgressRepository;
    @Mock private CertificateRepository certificateRepository;
    @Mock private UserRepository userRepository;
    @Mock private JdbcTemplate jdbcTemplate;

    private InstructorRosterService service;
    private User instructor;
    private User outsider;
    private User admin;
    private User s1;
    private User s2;
    private Course course;
    private Lesson lesson1;
    private Lecture lecture1;

    @BeforeEach
    void setUp() {
        service = new InstructorRosterService(
                enrollmentRepository, courseRepository, courseInstructorRepository,
                lessonRepository, lessonProgressRepository, lectureRepository, lectureProgressRepository,
                certificateRepository, userRepository, jdbcTemplate
        );
        instructor = new User("Ada", "ada@olp.test", "hash", "instructor");
        instructor.setId(1);
        outsider = new User("Other", "other@olp.test", "hash", "instructor");
        outsider.setId(2);
        admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(3);
        s1 = new User("Alice", "alice@olp.test", "hash", "student");
        s1.setId(10);
        s2 = new User("Bob", "bob@olp.test", "hash", "student");
        s2.setId(11);

        course = new Course(instructor, "Java", "Desc", (com.olp.entity.CourseStatus) null);
        course.setId(50);

        lesson1 = new Lesson();
        lesson1.setId(201);
        lecture1 = new Lecture(course, "Intro", "https://youtu.be/abc", 0);
        lecture1.setId(301);
    }

    private Enrollment enrollment(User student, LocalDateTime enrolledAt) {
        Enrollment e = new Enrollment(student, course);
        e.setEnrolledAt(enrolledAt);
        return e;
    }

    @Test
    void resolveUserAndAccessControl_handlePrincipalEmailFallbackAndUnauthorized() {
        assertThrows(InvalidCredentialsException.class, () -> service.resolveUser(null));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken(instructor, null)));
        when(userRepository.findByEmail("ada@olp.test")).thenReturn(Optional.of(instructor));
        assertSame(instructor, service.resolveUser(new UsernamePasswordAuthenticationToken("ada@olp.test", null)));

        assertThrows(IllegalArgumentException.class, () -> service.getRosterSummary(null, instructor));
        assertThrows(InvalidCredentialsException.class, () -> service.getRosterSummary(50, null));
        when(courseRepository.findById(999)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getRosterSummary(999, instructor));

        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(50, 2)).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> service.getRosterSummary(50, outsider));
    }

    @Test
    void getCourseRosterAndSummary_computeProgressCertificatesSortingAndPagination() {
        when(courseRepository.findById(50)).thenReturn(Optional.of(course));
        when(lessonRepository.findByCourseId(50)).thenReturn(List.of(lesson1));
        when(lectureRepository.findByCourseIdOrderByOrderIndexAsc(50)).thenReturn(List.of(lecture1));

        Certificate cert = new Certificate();
        cert.setStudent(s1);
        cert.setCertificateCode("CERT-ALICE");
        cert.setIssuedAt(LocalDateTime.now().minusDays(1));
        when(certificateRepository.findByCourseId(50)).thenReturn(List.of(cert));

        Enrollment e1 = enrollment(s1, LocalDateTime.now().minusDays(5));
        Enrollment e2 = enrollment(s2, LocalDateTime.now().minusDays(45));
        when(enrollmentRepository.findByCourseIdOrderByEnrolledAtDesc(50)).thenReturn(List.of(e1, e2));
        when(enrollmentRepository.findAllByCourseIdWithSearch(50, "")).thenReturn(List.of(e1, e2));

        // s1: 1 lesson + 1 lecture = 100%, s2: 1 lesson + 0 lecture = 50%
        when(lessonProgressRepository.countCompletedByStudentIdAndLessonIds(10, Set.of(201))).thenReturn(1L);
        when(lectureProgressRepository.countCompletedByStudentIdAndLectureIds(10, Set.of(301))).thenReturn(1L);
        when(lessonProgressRepository.countCompletedByStudentIdAndLessonIds(11, Set.of(201))).thenReturn(1L);
        when(lectureProgressRepository.countCompletedByStudentIdAndLectureIds(11, Set.of(301))).thenReturn(0L);

        // Sort by progress DESC (in-memory sort path)
        CourseRosterResponse byProgressDesc = service.getCourseRoster(50, " ", 0, 10, "progress", "desc", instructor);
        assertEquals(2L, byProgressDesc.getTotalElements());
        assertEquals("Alice", byProgressDesc.getStudents().get(0).getName());
        assertEquals(100.0, byProgressDesc.getStudents().get(0).getProgressPercentage());
        assertTrue(byProgressDesc.getStudents().get(0).isCertificateIssued());
        assertEquals("CERT-ALICE", byProgressDesc.getStudents().get(0).getCertificateCode());
        assertEquals(50.0, byProgressDesc.getStudents().get(1).getProgressPercentage());
        assertEquals(1L, byProgressDesc.getSummary().getCompletedCount());
        assertEquals(1L, byProgressDesc.getSummary().getInProgressCount());
        assertEquals(75.0, byProgressDesc.getSummary().getAverageProgressPercentage());

        // Sort by lastActivity ASC + empty past-end page
        CourseRosterResponse byActivityAsc = service.getCourseRoster(50, null, 3, 5, "lastActivity", "asc", admin);
        assertTrue(byActivityAsc.getStudents().isEmpty());
        assertTrue(byActivityAsc.isLast());

        // DB-paginated sort path ("name", "email", default "enrolledAt")
        when(enrollmentRepository.findByCourseIdWithSearch(eq(50), eq("alice"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(e1)));
        CourseRosterResponse dbPage = service.getCourseRoster(50, " alice ", 0, 10, "name", "asc", instructor);
        assertEquals(1L, dbPage.getTotalElements());
        assertEquals("Alice", dbPage.getStudents().get(0).getName());

        // Empty roster summary
        when(enrollmentRepository.findByCourseIdOrderByEnrolledAtDesc(50)).thenReturn(List.of());
        CourseRosterSummaryResponse emptySummary = service.getRosterSummary(50, instructor);
        assertEquals(0L, emptySummary.getTotalEnrolled());
        assertEquals(0.0, emptySummary.getAverageProgressPercentage());
    }
}
