package com.olp.service;

import com.olp.dto.*;
import com.olp.entity.*;
import com.olp.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminModerationServiceTest {

    @Mock private ContentReportRepository reportRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private CourseDiscussionRepository discussionRepository;
    @Mock private DiscussionReplyRepository replyRepository;
    @Mock private ReviewRepository reviewRepository;
    @Mock private UserRepository userRepository;
    @Mock private NotificationService notificationService;
    @Mock private AdminAuditService adminAuditService;

    private AdminModerationService service;
    private User admin;
    private User student;
    private User reporter;
    private DiscussionReply reply;

    @BeforeEach
    void setUp() {
        service = new AdminModerationService(
                reportRepository, courseRepository, discussionRepository,
                replyRepository, reviewRepository, userRepository,
                notificationService, adminAuditService);
        admin = new User("Admin", "admin@olp.com", "hash", "admin", "active");
        admin.setId(1);
        student = new User("Author", "author@olp.com", "hash", "student", "active");
        student.setId(2);
        reporter = new User("Reporter", "rep@olp.com", "hash", "student", "active");
        reporter.setId(3);

        CourseDiscussion disc = new CourseDiscussion();
        disc.setId(10);
        reply = new DiscussionReply(disc, student, "Spam link here", false, false);
        reply.setId(50);
    }

    @Test
    void reportContent_HighSeverity_Success() {
        when(replyRepository.findById(50)).thenReturn(Optional.of(reply));
        when(reportRepository.save(any(ContentReport.class))).thenAnswer(inv -> {
            ContentReport r = inv.getArgument(0);
            r.setId(100);
            return r;
        });

        ContentReportRequest req = new ContentReportRequest();
        req.setTargetType("DISCUSSION_REPLY");
        req.setTargetId(50);
        req.setReason("Spam");
        req.setSeverity("HIGH");

        ContentReportResponse res = service.reportContent(reporter, req);
        assertEquals(3, res.getSeverityRank());
        assertEquals("PENDING", res.getStatus());
        assertEquals(2, res.getAuthorId());
    }

    @Test
    void moderateContent_RemoveReply_NotifiesAuthor() {
        ContentReport report = new ContentReport("DISCUSSION_REPLY", 50, student, reporter, "Spam", "HIGH", 3);
        report.setId(100);
        when(reportRepository.findById(100)).thenReturn(Optional.of(report));
        when(replyRepository.findById(50)).thenReturn(Optional.of(reply));
        when(reportRepository.save(any(ContentReport.class))).thenAnswer(inv -> inv.getArgument(0));

        ModerationActionRequest req = new ModerationActionRequest();
        req.setAction("REMOVE");
        req.setReason("Violates spam policy");

        ContentReportResponse res = service.moderateContent(admin, 100, req);
        assertEquals("REMOVED", res.getStatus());
        verify(replyRepository).delete(reply);
        verify(notificationService).notify(eq(student), eq("CONTENT_MODERATION"), any(NotificationPayload.class));
        verify(adminAuditService).recordLog(eq(admin), eq("CONTENT_REMOVED"), eq("DISCUSSION_REPLY"),
                eq("50"), anyString(), anyString(), eq("PENDING"), eq("REMOVED"), isNull());
    }

    @Test
    void moderateContent_EditReview_Success() {
        Review review = new Review(2, 10, 4, "Bad words here");
        review.setId(77);
        ContentReport report = new ContentReport("REVIEW", 77, student, reporter, "Profanity", "MEDIUM", 2);
        report.setId(101);
        when(reportRepository.findById(101)).thenReturn(Optional.of(report));
        when(reviewRepository.findById(77)).thenReturn(Optional.of(review));
        when(reportRepository.save(any(ContentReport.class))).thenAnswer(inv -> inv.getArgument(0));

        ModerationActionRequest req = new ModerationActionRequest();
        req.setAction("EDIT");
        req.setReason("Redacted profanity");
        req.setEditedContent("Helpful course overall");

        ContentReportResponse res = service.moderateContent(admin, 101, req);
        assertEquals("EDITED", res.getStatus());
        assertEquals("Helpful course overall", review.getComment());
        verify(reviewRepository).save(review);
        verify(notificationService).notify(eq(student), eq("CONTENT_MODERATION"), any(NotificationPayload.class));
    }

    @Test
    void moderationQueueDetailsValidationEditCourseDiscussionAndDismiss() {
        // Validation guards
        assertThrows(IllegalArgumentException.class, () -> service.reportContent(null, new ContentReportRequest()));
        assertThrows(IllegalArgumentException.class, () -> service.reportContent(reporter, null));

        ContentReportRequest badType = new ContentReportRequest();
        badType.setTargetType("UNKNOWN");
        badType.setTargetId(1);
        badType.setReason("Spam");
        assertThrows(IllegalArgumentException.class, () -> service.reportContent(reporter, badType));

        ContentReportRequest badSev = new ContentReportRequest();
        badSev.setTargetType("COURSE");
        badSev.setTargetId(10);
        badSev.setReason("Bad");
        badSev.setSeverity("EXTREME");
        assertThrows(IllegalArgumentException.class, () -> service.reportContent(reporter, badSev));

        // Report course + default MEDIUM severity
        Course course = new Course(student, "CS101", "Original desc", CourseStatus.PUBLISHED);
        course.setId(10);
        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(reportRepository.save(any(ContentReport.class))).thenAnswer(inv -> {
            ContentReport r = inv.getArgument(0);
            r.setId(201);
            return r;
        });

        ContentReportRequest courseReq = new ContentReportRequest();
        courseReq.setTargetType("course");
        courseReq.setTargetId(10);
        courseReq.setReason("Misleading title");
        ContentReportResponse courseRep = service.reportContent(reporter, courseReq);
        assertEquals("MEDIUM", courseRep.getSeverity());
        assertEquals(2, courseRep.getSeverityRank());
        assertEquals("CS101", courseRep.getContentPreview());

        // Report discussion & review + CRITICAL rank=4
        CourseDiscussion disc = new CourseDiscussion();
        disc.setId(30);
        disc.setTitle("Thread Title");
        disc.setContent("Thread Body");
        disc.setStudent(student);
        when(discussionRepository.findById(30)).thenReturn(Optional.of(disc));
        ContentReportRequest discReq = new ContentReportRequest();
        discReq.setTargetType("DISCUSSION");
        discReq.setTargetId(30);
        discReq.setReason("Abuse");
        discReq.setSeverity("CRITICAL");
        ContentReportResponse discRep = service.reportContent(reporter, discReq);
        assertEquals(4, discRep.getSeverityRank());

        // getModerationQueue defaults status=PENDING + getReportDetails
        ContentReport rCourse = new ContentReport("COURSE", 10, student, reporter, "Issue", "LOW", 1);
        rCourse.setId(202);
        when(reportRepository.findQueuePrioritized("PENDING", null, null)).thenReturn(List.of(rCourse));
        List<ContentReportResponse> q = service.getModerationQueue("  ", "", null);
        assertEquals(1, q.size());
        assertEquals("LOW", q.get(0).getSeverity());

        when(reportRepository.findById(202)).thenReturn(Optional.of(rCourse));
        assertEquals(202, service.getReportDetails(202).getId());
        when(reportRepository.findById(999)).thenReturn(Optional.empty());
        assertThrows(com.olp.exception.ResourceNotFoundException.class, () -> service.getReportDetails(999));

        // moderateContent validation & DISMISS does not notify author
        assertThrows(IllegalArgumentException.class, () -> service.moderateContent(admin, 202, null));
        ModerationActionRequest badAct = new ModerationActionRequest();
        badAct.setAction("NUKE");
        assertThrows(IllegalArgumentException.class, () -> service.moderateContent(admin, 202, badAct));

        ModerationActionRequest emptyEdit = new ModerationActionRequest();
        emptyEdit.setAction("EDIT");
        assertThrows(IllegalArgumentException.class, () -> service.moderateContent(admin, 202, emptyEdit));

        ModerationActionRequest dismiss = new ModerationActionRequest();
        dismiss.setAction("DISMISS");
        when(reportRepository.save(any(ContentReport.class))).thenAnswer(inv -> inv.getArgument(0));
        ContentReportResponse disRes = service.moderateContent(admin, 202, dismiss);
        assertEquals("DISMISSED", disRes.getStatus());
        assertEquals("Policy compliance moderation", disRes.getModeratorNotes());
        verify(notificationService, never()).notify(any(), eq("CONTENT_MODERATION"), any(com.olp.dto.NotificationPayload.class));

        // EDIT COURSE & REMOVE COURSE & EDIT/REMOVE DISCUSSION
        ModerationActionRequest editCourse = new ModerationActionRequest();
        editCourse.setAction("EDIT");
        editCourse.setReason("Sanitize title");
        editCourse.setEditedTitle("CS101 Clean");
        editCourse.setEditedContent("Clean desc");
        service.moderateContent(admin, 202, editCourse);
        assertEquals("CS101 Clean", course.getTitle());
        assertEquals("Clean desc", course.getDescription());

        ModerationActionRequest removeCourse = new ModerationActionRequest();
        removeCourse.setAction("REMOVE");
        removeCourse.setReason("Plagiarism");
        service.moderateContent(admin, 202, removeCourse);
        assertEquals(CourseStatus.DRAFT, course.getStatus());
        assertEquals("Moderation removal: Plagiarism", course.getRejectionReason());

        ContentReport rDisc = new ContentReport("DISCUSSION", 30, student, reporter, "Spam", "HIGH", 3);
        rDisc.setId(203);
        when(reportRepository.findById(203)).thenReturn(Optional.of(rDisc));
        ModerationActionRequest editDisc = new ModerationActionRequest();
        editDisc.setAction("EDIT");
        editDisc.setEditedTitle("Clean Thread");
        editDisc.setEditedContent("Clean Content");
        service.moderateContent(admin, 203, editDisc);
        assertEquals("Clean Thread", disc.getTitle());
        assertEquals("Clean Content", disc.getContent());

        ModerationActionRequest removeDisc = new ModerationActionRequest();
        removeDisc.setAction("REMOVE");
        service.moderateContent(admin, 203, removeDisc);
        verify(discussionRepository).delete(disc);
    }
}
