package com.olp.service;

import com.olp.dto.CourseDetailResponse;
import com.olp.dto.CourseInstructorResponse;
import com.olp.dto.EnrollmentResponse;
import com.olp.dto.LectureResponse;
import com.olp.dto.PublicCourseResponse;
import com.olp.entity.Course;
import com.olp.entity.CourseInstructor;
import com.olp.entity.CourseInstructorRole;
import com.olp.entity.CourseStatus;
import com.olp.entity.Enrollment;
import com.olp.entity.InstructorProfile;
import com.olp.entity.Lecture;
import com.olp.entity.User;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseCatalogServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private LectureRepository lectureRepository;
    @Mock private ReviewRepository reviewRepository;
    @Mock private BookmarkRepository bookmarkRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private UserRepository userRepository;
    @Mock private CourseInstructorRepository courseInstructorRepository;
    @Mock private InstructorProfileRepository instructorProfileRepository;
    @Mock private CoursePricingService coursePricingService;

    @InjectMocks
    private CourseCatalogService service;

    private Course course;
    private User instructor;

    @BeforeEach
    void setUp() {
        instructor = new User("Ivy", "ivy@olp.com", "hash", "instructor", "active");
        instructor.setId(10);
        course = new Course(instructor, "Java", "desc", CourseStatus.PUBLISHED);
        course.setId(1);
        Lecture lecture = new Lecture(course, "Intro", "https://youtu.be/dQw4w9WgXcQ", "dQw4w9WgXcQ", 1);
        lecture.setId(100);
        lenient().when(courseRepository.findById(1)).thenReturn(Optional.of(course));
        lenient().when(lectureRepository.findByCourseIdOrderByOrderIndexAsc(1)).thenReturn(List.of(lecture));
    }

    private void assertMasked(LectureResponse l) {
        assertEquals("Intro", l.getTitle());
        assertEquals(1, l.getOrderIndex());
        assertNull(l.getVideoUrl());
        assertNull(l.getYoutubeUrl());
        assertNull(l.getVideoId());
        assertNull(l.getEmbedUrl());
        assertNull(l.getThumbnailUrl());
        assertTrue(l.isLocked());
    }

    @Test
    void anonymousVisitorGetsMaskedLectures() {
        assertMasked(service.getCourseLectures(1, null).get(0));
    }

    @Test
    void nonEnrolledStudentGetsMaskedLectures() {
        User student = new User("Sam", "sam@olp.com", "hash", "student", "active");
        student.setId(20);
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 1)).thenReturn(false);
        assertMasked(service.getCourseLectures(1, student).get(0));
    }

    @Test
    void enrolledStudentGetsVideoData() {
        User student = new User("Sam", "sam@olp.com", "hash", "student", "active");
        student.setId(20);
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 1)).thenReturn(true);
        LectureResponse l = service.getCourseLectures(1, student).get(0);
        assertEquals("dQw4w9WgXcQ", l.getVideoId());
        assertNotNull(l.getVideoUrl());
        assertFalse(l.isLocked());
    }

    @Test
    void owningInstructorGetsVideoData() {
        LectureResponse l = service.getCourseLectures(1, instructor).get(0);
        assertEquals("dQw4w9WgXcQ", l.getVideoId());
        assertFalse(l.isLocked());
    }

    @Test
    void adminCanViewContent() {
        User admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(99);
        LectureResponse l = service.getCourseLectures(1, admin).get(0);
        assertEquals("dQw4w9WgXcQ", l.getVideoId());
        assertNotNull(l.getVideoUrl());
        assertFalse(l.isLocked());
    }

    @Test
    void courseDetailMasksLecturesForAnonymous() {
        assertMasked(service.getCourseDetail(1, null).getLectures().get(0));
    }

    // ===== FR-I07: Draft visibility & access control =====

    @Test
    void draftCourse_HiddenFromPublicCatalog() {
        Course draftCourse = new Course(instructor, "Secret Draft", "WIP", CourseStatus.DRAFT);
        draftCourse.setId(2);
        Course pendingCourse = new Course(instructor, "Pending Review", "WIP", CourseStatus.PENDING_REVIEW);
        pendingCourse.setId(3);
        Course archivedCourse = new Course(instructor, "Archived", "Old", CourseStatus.ARCHIVED);
        archivedCourse.setId(4);

        when(courseRepository.findAll()).thenReturn(List.of(course, draftCourse, pendingCourse, archivedCourse));

        List<PublicCourseResponse> catalog = service.getPublishedCourses(null, null);

        assertEquals(1, catalog.size());
        assertEquals(1, catalog.get(0).getId());
    }

    @Test
    void draftCourse_StudentDeniedAccessToDetailAndLecturesAndEnroll() {
        course.setStatus(CourseStatus.DRAFT);
        User student = new User("Sam", "sam@olp.com", "hash", "student", "active");
        student.setId(20);

        assertThrows(AccessDeniedException.class, () -> service.getCourseDetail(1, student));
        assertThrows(AccessDeniedException.class, () -> service.getCourseLectures(1, student));
        assertThrows(AccessDeniedException.class, () -> service.enrollCourse(student, 1));
    }

    @Test
    void draftCourse_AnonymousDeniedAccess() {
        course.setStatus(CourseStatus.DRAFT);

        assertThrows(AccessDeniedException.class, () -> service.getCourseDetail(1, null));
        assertThrows(AccessDeniedException.class, () -> service.getCourseLectures(1, null));
    }

    @Test
    void draftCourse_UnassociatedInstructorDeniedAccess() {
        course.setStatus(CourseStatus.DRAFT);
        User stranger = new User("Other", "other@olp.com", "hash", "instructor", "active");
        stranger.setId(99);
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(1, 99)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.getCourseDetail(1, stranger));
        assertThrows(AccessDeniedException.class, () -> service.getCourseLectures(1, stranger));
    }

    @Test
    void draftCourse_VisibleToAssociatedCoInstructorAndOwnerAndAdmin() {
        course.setStatus(CourseStatus.DRAFT);
        User coInstructor = new User("Co", "co@olp.com", "hash", "instructor", "active");
        coInstructor.setId(30);
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(1, 30)).thenReturn(true);

        User admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(99);

        CourseDetailResponse ownerDetail = service.getCourseDetail(1, instructor);
        CourseDetailResponse coDetail = service.getCourseDetail(1, coInstructor);
        CourseDetailResponse adminDetail = service.getCourseDetail(1, admin);

        assertEquals("DRAFT", ownerDetail.getStatus());
        assertEquals("DRAFT", coDetail.getStatus());
        assertEquals("DRAFT", adminDetail.getStatus());
        assertFalse(service.getCourseLectures(1, coInstructor).get(0).isLocked());
    }

    // ===== FR-I59: Multiple Instructors on Public / Course Detail Endpoints =====

    @Test
    void publishedCourse_InstructorsVisibleToPublicAndDetailIncludesTeam() {
        User coInstructor = new User("Dr. Ada", "ada@olp.com", "hash", "instructor", "active");
        coInstructor.setId(30);

        when(courseInstructorRepository.findByCourseIdWithInstructor(1)).thenReturn(List.of(
                new CourseInstructor(course, coInstructor, CourseInstructorRole.CO_INSTRUCTOR),
                new CourseInstructor(course, instructor, CourseInstructorRole.OWNER)
        ));
        when(instructorProfileRepository.findByInstructorIdIn(anyList())).thenReturn(List.of(
                new InstructorProfile(instructor, "Ph.D. CS", "Java", "Course creator"),
                new InstructorProfile(coInstructor, "M.Sc. SE", "Testing", "Co-instructor")
        ));

        List<CourseInstructorResponse> publicList = service.getCourseInstructors(1, null);
        CourseDetailResponse detail = service.getCourseDetail(1, null);

        assertEquals(2, publicList.size());
        assertEquals(CourseInstructorRole.OWNER, publicList.get(0).getRole());
        assertEquals(10, publicList.get(0).getInstructorId());
        assertEquals("Ph.D. CS", publicList.get(0).getQualifications());

        assertEquals(CourseInstructorRole.CO_INSTRUCTOR, publicList.get(1).getRole());
        assertEquals(30, publicList.get(1).getInstructorId());
        assertEquals("Testing", publicList.get(1).getExpertiseAreas());

        assertEquals(2, detail.getInstructors().size());
    }

    @Test
    void draftCourse_InstructorsDeniedToStudentAndAnonymous() {
        course.setStatus(CourseStatus.DRAFT);
        User student = new User("Sam", "sam@olp.com", "hash", "student", "active");
        student.setId(20);

        assertThrows(AccessDeniedException.class, () -> service.getCourseInstructors(1, null));
        assertThrows(AccessDeniedException.class, () -> service.getCourseInstructors(1, student));
    }

    @Test
    void enrollCourse_ThrowsWhenEnrollmentLimitReached() {
        course.setEnrollmentLimit(10);
        User student = new User("Sam", "sam@olp.com", "hash", "student", "active");
        student.setId(20);

        when(coursePricingService.isEnrollmentLimitReached(course)).thenReturn(true);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> service.enrollCourse(student, 1));
        assertTrue(ex.getMessage().contains("enrollment limit has been reached"));
    }

    @Test
    void enrollCourse_SucceedsWhenBelowEnrollmentLimit() {
        course.setEnrollmentLimit(10);
        User student = new User("Sam", "sam@olp.com", "hash", "student", "active");
        student.setId(20);

        when(coursePricingService.isEnrollmentLimitReached(course)).thenReturn(false);
        when(enrollmentRepository.existsByStudentIdAndCourseId(20, 1)).thenReturn(false);

        EnrollmentResponse resp = service.enrollCourse(student, 1);
        assertNotNull(resp);
        assertTrue(resp.success());
        verify(enrollmentRepository).save(any(Enrollment.class));
    }

    @Test
    void getCoursePricing_DelegatesToPricingService() {
        com.olp.dto.CoursePricingResponse mockResp = new com.olp.dto.CoursePricingResponse();
        mockResp.setCourseId(1);
        mockResp.setBasePrice(new java.math.BigDecimal("500.00"));
        when(coursePricingService.calculatePricing(1)).thenReturn(mockResp);

        com.olp.dto.CoursePricingResponse result = service.getCoursePricing(1);
        assertNotNull(result);
        assertEquals(new java.math.BigDecimal("500.00"), result.getBasePrice());
    }

    // ===== Issue #281: N+1 and Full Table Scan Elimination Verification =====

    @Test
    void getPublishedCourses_UsesBatchRepositoryQueries_EliminatingNPlusOne() {
        Course c1 = new Course(instructor, "Course 1", "Desc 1", CourseStatus.PUBLISHED);
        c1.setId(101);
        Course c2 = new Course(instructor, "Course 2", "Desc 2", CourseStatus.PUBLISHED);
        c2.setId(102);

        User student = new User("Sam", "sam@olp.com", "hash", "student", "active");
        student.setId(20);

        when(courseRepository.findPublishedCourses((String) null)).thenReturn(List.of(c1, c2));
        when(lectureRepository.countLecturesByCourseIds(List.of(101, 102))).thenReturn(List.of(
                new Object[]{101, 8},
                new Object[]{102, 14}
        ));
        when(reviewRepository.findReviewStatsByCourseIds(List.of(101, 102))).thenReturn(List.of(
                new Object[]{101, 5, 4.6},
                new Object[]{102, 12, 4.85}
        ));
        when(enrollmentRepository.findEnrolledCourseIds(20, List.of(101, 102))).thenReturn(java.util.Set.of(101));
        when(bookmarkRepository.findBookmarkedCourseIds(20, List.of(101, 102))).thenReturn(java.util.Set.of(102));

        List<PublicCourseResponse> result = service.getPublishedCourses(null, student);

        assertEquals(2, result.size());

        PublicCourseResponse resp1 = result.get(0);
        assertEquals(101, resp1.getId());
        assertEquals(8, resp1.getTotalLectures());
        assertEquals(5, resp1.getTotalReviews());
        assertEquals(4.6, resp1.getAverageRating(), 0.0001);
        assertTrue(resp1.isEnrolled());
        assertFalse(resp1.isBookmarked());

        PublicCourseResponse resp2 = result.get(1);
        assertEquals(102, resp2.getId());
        assertEquals(14, resp2.getTotalLectures());
        assertEquals(12, resp2.getTotalReviews());
        assertEquals(4.9, resp2.getAverageRating(), 0.0001);
        assertFalse(resp2.isEnrolled());
        assertTrue(resp2.isBookmarked());

        // Verify batch queries were invoked exactly once
        verify(courseRepository).findPublishedCourses((String) null);
        verify(courseRepository, never()).findAll();
        verify(lectureRepository).countLecturesByCourseIds(List.of(101, 102));
        verify(reviewRepository).findReviewStatsByCourseIds(List.of(101, 102));
        verify(enrollmentRepository).findEnrolledCourseIds(20, List.of(101, 102));
        verify(bookmarkRepository).findBookmarkedCourseIds(20, List.of(101, 102));

        // Verify per-row N+1 queries were NOT invoked
        verify(lectureRepository, never()).countByCourseId(101);
        verify(lectureRepository, never()).countByCourseId(102);
        verify(reviewRepository, never()).findAverageRatingByCourseId(101);
        verify(reviewRepository, never()).findAverageRatingByCourseId(102);
        verify(reviewRepository, never()).findByCourseIdOrderByCreatedAtDesc(101);
        verify(reviewRepository, never()).findByCourseIdOrderByCreatedAtDesc(102);
        verify(enrollmentRepository, never()).existsByStudentIdAndCourseId(20, 101);
        verify(enrollmentRepository, never()).existsByStudentIdAndCourseId(20, 102);
        verify(bookmarkRepository, never()).existsByStudentIdAndCourseId(20, 101);
        verify(bookmarkRepository, never()).existsByStudentIdAndCourseId(20, 102);
    }

    @Test
    void getPublishedCourses_Paginated_ReturnsPageOfResponses() {
        Course c1 = new Course(instructor, "Java Spring", "Desc", CourseStatus.PUBLISHED);
        c1.setId(101);
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(0, 10);
        org.springframework.data.domain.Page<Course> coursePage =
                new org.springframework.data.domain.PageImpl<>(List.of(c1), pageable, 1);

        when(courseRepository.findPublishedCourses("spring", pageable)).thenReturn(coursePage);
        when(lectureRepository.countLecturesByCourseIds(List.of(101))).thenReturn(List.<Object[]>of(new Object[]{101, 5}));

        org.springframework.data.domain.Page<PublicCourseResponse> result =
                service.getPublishedCourses("spring", null, pageable);

        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        assertEquals(101, result.getContent().get(0).getId());
        assertEquals(5, result.getContent().get(0).getTotalLectures());
        verify(courseRepository).findPublishedCourses("spring", pageable);
    }

    @Test
    void getCourseDetail_UsesCountByCourseId_AvoidsHydratingFullEntities() {
        when(reviewRepository.countByCourseId(1)).thenReturn(7L);
        when(reviewRepository.findAverageRatingByCourseId(1)).thenReturn(4.5);

        CourseDetailResponse detail = service.getCourseDetail(1, null);

        assertEquals(7, detail.getTotalReviews());
        assertEquals(4.5, detail.getAverageRating(), 0.0001);
        verify(reviewRepository).countByCourseId(1);
        verify(reviewRepository, never()).findByCourseIdOrderByCreatedAtDesc(1);
    }

    @Test
    void testCourseDetailPricingCertificatesAndVisibilityBranches_KillsMutants() {
        User enrolledStudent = new User("Sam", "sam@olp.com", "hash", "student", "active");
        enrolledStudent.setId(77);

        course.setPrice(new java.math.BigDecimal("500.00"));
        course.setDiscountType(com.olp.entity.DiscountType.PERCENTAGE);
        course.setDiscountValue(new java.math.BigDecimal("20.00"));
        course.setEnrollmentLimit(100);

        com.olp.dto.CoursePricingResponse pricingResp = new com.olp.dto.CoursePricingResponse();
        pricingResp.setCourseId(1);
        pricingResp.setDiscountAmount(new java.math.BigDecimal("100.00"));
        pricingResp.setDiscountedPrice(new java.math.BigDecimal("400.00"));
        pricingResp.setTaxRate(new java.math.BigDecimal("0.18"));
        pricingResp.setTaxAmount(new java.math.BigDecimal("72.00"));
        pricingResp.setFinalPayableAmount(new java.math.BigDecimal("472.00"));
        pricingResp.setEnrollmentLimitReached(true);

        when(coursePricingService.calculatePricing(course)).thenReturn(pricingResp);
        when(coursePricingService.calculatePricing(1)).thenReturn(pricingResp);
        when(enrollmentRepository.existsByStudentIdAndCourseId(77, 1)).thenReturn(true);
        when(bookmarkRepository.existsByStudentIdAndCourseId(77, 1)).thenReturn(true);
        when(reviewRepository.findAverageRatingByCourseId(1)).thenReturn(null);
        when(reviewRepository.countByCourseId(1)).thenReturn(0L);

        CourseDetailResponse detail = service.getCourseDetail(1, enrolledStudent);
        assertEquals("https://youtu.be/dQw4w9WgXcQ", detail.getLectures().get(0).getVideoUrl());
        assertEquals(new java.math.BigDecimal("500.00"), detail.getPrice());
        assertEquals(new java.math.BigDecimal("100.00"), detail.getDiscountAmount());
        assertEquals(new java.math.BigDecimal("400.00"), detail.getDiscountedPrice());
        assertEquals(new java.math.BigDecimal("0.18"), detail.getTaxRate());
        assertEquals(new java.math.BigDecimal("72.00"), detail.getTaxAmount());
        assertEquals(new java.math.BigDecimal("472.00"), detail.getFinalPayableAmount());
        assertEquals(100, detail.getEnrollmentLimit());
        assertTrue(detail.isEnrollmentLimitReached());
        assertTrue(detail.isEnrolled());
        assertTrue(detail.isBookmarked());

        // getCoursePricing delegates when pricing service present
        assertSame(pricingResp, service.getCoursePricing(1));

        // getCoursePricing fallback when pricing service null
        org.springframework.test.util.ReflectionTestUtils.setField(service, "coursePricingService", null);
        com.olp.dto.CoursePricingResponse fallbackPricing = service.getCoursePricing(1);
        assertEquals(1, fallbackPricing.getCourseId());
        assertEquals("Java", fallbackPricing.getCourseTitle());
        assertEquals(new java.math.BigDecimal("500.00"), fallbackPricing.getBasePrice());
        assertEquals(new java.math.BigDecimal("500.00"), fallbackPricing.getInstructorPrice());
        assertFalse(fallbackPricing.isFree());
        assertEquals(100, fallbackPricing.getEnrollmentLimit());

        // getCourseCertificates empty when certificateRepository is null vs populated
        assertTrue(service.getCourseCertificates(1, instructor).isEmpty());
        CertificateRepository certRepo = mock(CertificateRepository.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "certificateRepository", certRepo);
        com.olp.entity.Certificate cert = new com.olp.entity.Certificate();
        cert.setCourse(course);
        cert.setStudent(enrolledStudent);
        when(certRepo.findByCourseId(1)).thenReturn(List.of(cert));
        assertEquals(1, service.getCourseCertificates(1, instructor).size());

        // Draft course detail denies content view to non-associated user
        Course draftCourse = new Course(instructor, "Draft", "d", CourseStatus.DRAFT);
        draftCourse.setId(2);
        when(courseRepository.findById(2)).thenReturn(Optional.of(draftCourse));
        assertThrows(AccessDeniedException.class, () -> service.getCourseDetail(2, enrolledStudent));
        // Associated instructor can view draft content
        Lecture draftLec = new Lecture(draftCourse, "L", "https://youtu.be/abc", "abc", 1);
        when(lectureRepository.findByCourseIdOrderByOrderIndexAsc(2)).thenReturn(List.of(draftLec));
        CourseDetailResponse ownerDraft = service.getCourseDetail(2, instructor);
        assertEquals("https://youtu.be/abc", ownerDraft.getLectures().get(0).getVideoUrl());
    }
}
