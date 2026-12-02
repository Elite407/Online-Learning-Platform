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
}
