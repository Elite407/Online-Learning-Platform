package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.NotificationTemplate;
import com.olp.entity.PlatformAnnouncement;
import com.olp.entity.User;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminCommunicationServiceTest {

    @Mock private NotificationTemplateRepository templateRepository;
    @Mock private PlatformAnnouncementRepository announcementRepository;
    @Mock private UserRepository userRepository;
    @Mock private EnrollmentRepository enrollmentRepository;
    @Mock private NotificationService notificationService;
    @Mock private AdminAuditService adminAuditService;

    private AdminCommunicationService service;
    private User admin;
    private User student;
    private User instructor;

    @BeforeEach
    void setUp() {
        service = new AdminCommunicationService(
                templateRepository, announcementRepository, userRepository,
                enrollmentRepository, notificationService, adminAuditService);
        admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);
        student = new User("Alice", "alice@olp.com", "hash", "student", "active");
        student.setId(2);
        instructor = new User("Prof", "prof@olp.com", "hash", "instructor", "active");
        instructor.setId(3);
    }

    @Test
    void upsertAndPreviewTemplate_Success() {
        NotificationTemplate saved = new NotificationTemplate(
                "ENROLLMENT_CONFIRM", "Enrollment", "BOTH",
                "Welcome to {{courseTitle}}", "Hi {{studentName}}, enjoy!", "{{courseTitle}},{{studentName}}", true, admin);
        when(templateRepository.findByTemplateKey("ENROLLMENT_CONFIRM")).thenReturn(Optional.of(saved));
        when(templateRepository.save(any(NotificationTemplate.class))).thenAnswer(inv -> inv.getArgument(0));

        NotificationTemplateRequest req = new NotificationTemplateRequest();
        req.setSubject("Welcome to {{courseTitle}}");
        req.setBodyTemplate("Hi {{studentName}}, enjoy!");
        req.setChannel("BOTH");
        NotificationTemplateResponse res = service.upsertTemplate(admin, "enrollment-confirm", req);
        assertEquals("ENROLLMENT_CONFIRM", res.getTemplateKey());

        Map<String, String> preview = service.renderTemplatePreview("ENROLLMENT_CONFIRM",
                Map.of("courseTitle", "Java 101", "studentName", "Alice"));
        assertEquals("Welcome to Java 101", preview.get("subject"));
        assertEquals("Hi Alice, enjoy!", preview.get("body"));
    }

    @Test
    void broadcastAnnouncement_StudentsSegment_Success() {
        when(userRepository.findAll()).thenReturn(List.of(admin, student, instructor));
        when(announcementRepository.save(any(PlatformAnnouncement.class))).thenAnswer(inv -> {
            PlatformAnnouncement a = inv.getArgument(0);
            a.setId(10);
            return a;
        });

        PlatformAnnouncementRequest req = new PlatformAnnouncementRequest();
        req.setTitle("Maintenance");
        req.setContent("Scheduled tonight");
        req.setTargetSegment("STUDENTS");
        req.setSendEmail(false);

        PlatformAnnouncementResponse res = service.broadcastAnnouncement(admin, req);
        assertEquals(1, res.getRecipientCount());
        assertEquals("SENT", res.getStatus());
        verify(notificationService).notifyUsers(argThat(list -> {
            int count = 0;
            for (User ignored : list) count++;
            return count == 1;
        }), eq("PLATFORM_ANNOUNCEMENT"), any(NotificationPayload.class));
    }

    @Test
    void broadcastAnnouncement_CourseSegmentWithoutCourseId_Throws() {
        PlatformAnnouncementRequest req = new PlatformAnnouncementRequest();
        req.setTitle("Course Notice");
        req.setContent("Hello");
        req.setTargetSegment("COURSE");

        assertThrows(IllegalArgumentException.class,
                () -> service.broadcastAnnouncement(admin, req));
    }
}
