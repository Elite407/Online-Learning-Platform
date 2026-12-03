package com.olp.service;

import com.olp.dto.CourseAuditResponse;
import com.olp.entity.Course;
import com.olp.entity.CourseAudit;
import com.olp.entity.CourseStatus;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseAuditRepository;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseAuditServiceTest {

    @Mock private CourseAuditRepository courseAuditRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private CourseInstructorRepository courseInstructorRepository;

    private CourseAuditService service;
    private User owner;
    private User coInstructor;
    private User stranger;
    private User admin;
    private Course course;

    @BeforeEach
    void setUp() {
        service = new CourseAuditService(courseAuditRepository, courseRepository, courseInstructorRepository);
        owner = new User("Owner", "owner@olp.com", "pw", "instructor", "active");
        owner.setId(1);
        coInstructor = new User("Co", "co@olp.com", "pw", "instructor", "active");
        coInstructor.setId(2);
        stranger = new User("Stranger", "str@olp.com", "pw", "instructor", "active");
        stranger.setId(3);
        admin = new User("Admin", "adm@olp.com", "pw", "admin", "active");
        admin.setId(99);

        course = new Course(owner, "Java Architecture", "Desc", CourseStatus.PUBLISHED);
        course.setId(10);
    }

    @Test
    void recordAudit_validatesInputsAndSerializesStringAndMapPayloads() {
        assertThrows(IllegalArgumentException.class,
                () -> service.recordAudit(null, owner, "UPDATE", "title", "a", "b"));
        assertThrows(IllegalArgumentException.class,
                () -> service.recordAudit(course, null, "UPDATE", "title", "a", "b"));

        when(courseAuditRepository.save(any(CourseAudit.class))).thenAnswer(inv -> {
            CourseAudit ca = inv.getArgument(0);
            ca.setId(50);
            return ca;
        });

        CourseAudit blankAction = service.recordAudit(course, owner, "   ", "price", "100", "200");
        assertEquals("COURSE_MODIFICATION", blankAction.getActionType());
        assertEquals("price", blankAction.getChangedFields());

        CourseAudit fromMaps = service.recordAudit(course, owner, " STATUS_CHANGE ", "status",
                Map.of(), Map.of("status", "PUBLISHED"));
        assertEquals(50, fromMaps.getId());
        assertEquals("STATUS_CHANGE", fromMaps.getActionType());
        assertEquals("{}", fromMaps.getPreviousValues());
        assertTrue(fromMaps.getNewValues().contains("PUBLISHED"));
        verify(courseAuditRepository, times(2)).save(any(CourseAudit.class));
    }

    @Test
    void getAuditsForCourse_enforcesAuthOwnershipAndMapsResponses() {
        assertThrows(InvalidCredentialsException.class, () -> service.getAuditsForCourse(null, 10));
        when(courseRepository.findById(999)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getAuditsForCourse(owner, 999));

        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(courseInstructorRepository.existsByCourseIdAndInstructorId(10, 3)).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> service.getAuditsForCourse(stranger, 10));

        CourseAudit entry = new CourseAudit(course, owner, "PRICE_UPDATE", "price", "{\"p\":100}", "{\"p\":200}");
        entry.setId(77);
        when(courseAuditRepository.findByCourseIdOrderByCreatedAtDesc(10)).thenReturn(List.of(entry));

        List<CourseAuditResponse> ownerList = service.getAuditsForCourse(owner, 10);
        assertEquals(1, ownerList.size());
        assertEquals(77, ownerList.get(0).getId());
        assertEquals(10, ownerList.get(0).getCourseId());
        assertEquals("PRICE_UPDATE", ownerList.get(0).getActionType());

        when(courseInstructorRepository.existsByCourseIdAndInstructorId(10, 2)).thenReturn(true);
        assertEquals(1, service.getAuditsForCourse(coInstructor, 10).size());
        assertEquals(1, service.getAuditsForCourse(admin, 10).size());

        // Constructor without CourseInstructorRepository still works for owner
        CourseAuditService twoArg = new CourseAuditService(courseAuditRepository, courseRepository);
        assertEquals(1, twoArg.getAuditsForCourse(owner, 10).size());
    }
}
