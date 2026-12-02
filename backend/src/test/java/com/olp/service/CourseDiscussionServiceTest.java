package com.olp.service;

import com.olp.dto.CourseDiscussionRequest;
import com.olp.dto.CourseDiscussionResponse;
import com.olp.dto.DiscussionModerationLogResponse;
import com.olp.dto.DiscussionModerationRequest;
import com.olp.dto.DiscussionQuestionRequest;
import com.olp.dto.DiscussionReplyRequest;
import com.olp.dto.DiscussionReplyResponse;
import com.olp.dto.DiscussionThreadResponse;
import com.olp.dto.NotificationPayload;
import com.olp.entity.Course;
import com.olp.entity.CourseDiscussion;
import com.olp.entity.CourseDiscussionReply;
import com.olp.entity.CourseStatus;
import com.olp.entity.DiscussionModerationLog;
import com.olp.entity.DiscussionReply;
import com.olp.entity.Lecture;
import com.olp.entity.User;
import com.olp.exception.InvalidCredentialsException;
import com.olp.exception.ResourceNotFoundException;
import com.olp.repository.CourseDiscussionReplyRepository;
import com.olp.repository.CourseDiscussionRepository;
import com.olp.repository.CourseInstructorRepository;
import com.olp.repository.CourseRepository;
import com.olp.repository.DiscussionModerationLogRepository;
import com.olp.repository.DiscussionReplyRepository;
import com.olp.repository.EnrollmentRepository;
import com.olp.repository.LectureRepository;
import com.olp.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseDiscussionServiceTest {

    @Mock
    private CourseDiscussionRepository discussionRepository;

    @Mock
    private DiscussionReplyRepository replyRepository;

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private LectureRepository lectureRepository;

    @Mock
    private CourseInstructorRepository courseInstructorRepository;

    @Mock
    private CourseDiscussionReplyRepository courseDiscussionReplyRepository;

    @Mock
    private DiscussionModerationLogRepository moderationLogRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private NotificationService mainNotificationService;

    @Mock
    private StudentNotificationService notificationService;

    @InjectMocks
    private CourseDiscussionService discussionService;

    private User student;
    private User instructor;
    private Course course;
    private CourseDiscussion discussion;

    @BeforeEach
    void setUp() {
        student = new User();
        student.setId(1);
        student.setName("Alice");
        student.setRole("student");

        instructor = new User();
        instructor.setId(2);
        instructor.setName("Dr. Bob");
        instructor.setRole("instructor");

        course = new Course();
        course.setId(10);
        course.setTitle("Data Structures");
        course.setInstructor(instructor);

        discussion = new CourseDiscussion(course, student, "Question about BST", "How does delete work?", "QUESTIONS", null);
        discussion.setId(100);
        discussion.setCreatedAt(LocalDateTime.now());
    }

    @Test
    void testCreateDiscussion_EnrolledStudent_Success() {
        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(1, 10)).thenReturn(true);
        when(discussionRepository.save(any(CourseDiscussion.class))).thenAnswer(i -> {
            CourseDiscussion d = i.getArgument(0);
            d.setId(101);
            return d;
        });

        CourseDiscussionRequest req = new CourseDiscussionRequest("Graph DFS", "What is visited set?", "GENERAL", null);
        CourseDiscussionResponse res = discussionService.createDiscussion(student, 10, req);

        assertNotNull(res);
        assertEquals("Graph DFS", res.getTitle());
        verify(discussionRepository).save(any(CourseDiscussion.class));
    }

    @Test
    void testCreateDiscussion_NotEnrolled_ThrowsAccessDenied() {
        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(1, 10)).thenReturn(false);

        CourseDiscussionRequest req = new CourseDiscussionRequest("Graph DFS", "What is visited set?", "GENERAL", null);

        assertThrows(AccessDeniedException.class, () ->
                discussionService.createDiscussion(student, 10, req)
        );
    }

    @Test
    void testAddReply_Success() {
        when(discussionRepository.findById(100)).thenReturn(Optional.of(discussion));
        when(replyRepository.save(any(DiscussionReply.class))).thenAnswer(i -> {
            DiscussionReply r = i.getArgument(0);
            r.setId(500);
            return r;
        });

        DiscussionReplyRequest req = new DiscussionReplyRequest("You need to find inorder predecessor or successor.");
        DiscussionReplyResponse res = discussionService.replyToDiscussion(instructor, 100, req);

        assertNotNull(res);
        assertEquals("You need to find inorder predecessor or successor.", res.getContent());
        assertTrue(res.getIsInstructorReply());
    }

    @Test
    void testUpvoteDiscussion_Success() {
        when(discussionRepository.findById(100)).thenReturn(Optional.of(discussion));
        when(discussionRepository.save(any(CourseDiscussion.class))).thenAnswer(i -> i.getArgument(0));
        when(replyRepository.countByDiscussionId(100)).thenReturn(2);

        CourseDiscussionResponse response = discussionService.upvoteDiscussion(student, 100);
        assertNotNull(response);
        assertEquals(1, response.getUpvotes());
        assertEquals(2, response.getReplyCount());
    }

    @Test
    void testGetDiscussions_EnforcesEnrollmentOnlyForUnpublishedCoursesAndFiltersByCategory() {
        assertThrows(InvalidCredentialsException.class,
                () -> discussionService.getDiscussions(null, 10, "ALL"));

        when(courseRepository.findById(999)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> discussionService.getDiscussions(student, 999, null));

        course.setStatus(CourseStatus.DRAFT);
        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(1, 10)).thenReturn(false);
        assertThrows(AccessDeniedException.class,
                () -> discussionService.getDiscussions(student, 10, "ALL"));

        // Published course allows previewing discussions even before enrollment
        course.setStatus(CourseStatus.PUBLISHED);
        when(discussionRepository.findByCourseIdAndCategory(10, "QUESTIONS")).thenReturn(List.of(discussion));
        when(replyRepository.countByDiscussionId(100)).thenReturn(3);

        List<CourseDiscussionResponse> filtered = discussionService.getDiscussions(student, 10, " questions ");
        assertEquals(1, filtered.size());
        assertEquals(3, filtered.get(0).getReplyCount());
    }

    @Test
    void testGetDiscussionDetailsAndValidationErrors() {
        assertThrows(InvalidCredentialsException.class,
                () -> discussionService.getDiscussionDetails(null, 100));

        when(discussionRepository.findById(404)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> discussionService.getDiscussionDetails(student, 404));

        DiscussionReply reply = new DiscussionReply(discussion, instructor, "Answer body", true, false);
        reply.setId(77);
        when(discussionRepository.findById(100)).thenReturn(Optional.of(discussion));
        when(replyRepository.findByDiscussionIdOrderByCreatedAtAsc(100)).thenReturn(List.of(reply));

        Map<String, Object> details = discussionService.getDiscussionDetails(student, 100);
        assertNotNull(details.get("discussion"));
        assertEquals(1, ((List<?>) details.get("replies")).size());

        assertThrows(InvalidCredentialsException.class,
                () -> discussionService.createDiscussion(null, 10, new CourseDiscussionRequest("T", "C", "GENERAL", null)));
        assertThrows(IllegalArgumentException.class,
                () -> discussionService.createDiscussion(student, 10, new CourseDiscussionRequest("   ", "Body", "GENERAL", null)));
        assertThrows(IllegalArgumentException.class,
                () -> discussionService.createDiscussion(student, 10, new CourseDiscussionRequest("Title", "  ", "GENERAL", null)));
    }

    @Test
    void testReplyToDiscussion_InstructorMarksAnsweredAndNotifiesStudentWhileUnenrolledStudentDenied() {
        assertThrows(IllegalArgumentException.class,
                () -> discussionService.replyToDiscussion(student, 100, new DiscussionReplyRequest("  ")));

        when(discussionRepository.findById(100)).thenReturn(Optional.of(discussion));
        when(enrollmentRepository.existsByStudentIdAndCourseId(1, 10)).thenReturn(false);
        assertThrows(AccessDeniedException.class,
                () -> discussionService.replyToDiscussion(student, 100, new DiscussionReplyRequest("Reply text")));

        discussionService.setStudentNotificationService(notificationService);
        when(replyRepository.save(any(DiscussionReply.class))).thenAnswer(i -> i.getArgument(0));

        DiscussionReplyResponse replyRes = discussionService.replyToDiscussion(
                instructor, 100, new DiscussionReplyRequest("Check binary search tree invariant"));
        assertTrue(replyRes.getIsInstructorReply());
        assertTrue(discussion.getIsAnswered());
        verify(discussionRepository).save(discussion);
        verify(notificationService).createNotification(
                eq(student), eq(course), eq("DISCUSSION_REPLY"),
                contains("Question about BST"), any(), eq(100), contains("/discussions/100"));
    }

    @Test
    void testThreadedQuestionsRepliesTogglesAndViewerQueries() {
        User outsider = new User("Outsider", "out@olp.test", "hash", "student");
        outsider.setId(99);

        assertThrows(IllegalArgumentException.class,
                () -> discussionService.createQuestion(null, new DiscussionQuestionRequest("T", "B", null), student));
        assertThrows(IllegalArgumentException.class,
                () -> discussionService.createQuestion(10, new DiscussionQuestionRequest(" ", "B", null), student));
        assertThrows(IllegalArgumentException.class,
                () -> discussionService.createQuestion(10, new DiscussionQuestionRequest("T", " ", null), student));

        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(enrollmentRepository.existsByStudentIdAndCourseId(99, 10)).thenReturn(false);
        assertThrows(AccessDeniedException.class,
                () -> discussionService.createQuestion(10, new DiscussionQuestionRequest("T", "B", null), outsider));

        Lecture lecture = new Lecture(course, "Trees", "https://youtu.be/xyz", 0);
        lecture.setId(55);
        when(enrollmentRepository.existsByStudentIdAndCourseId(1, 10)).thenReturn(true);
        when(lectureRepository.findById(55)).thenReturn(Optional.of(lecture));
        when(discussionRepository.save(any(CourseDiscussion.class))).thenAnswer(inv -> {
            CourseDiscussion cd = inv.getArgument(0);
            if (cd.getId() == null) cd.setId(200);
            return cd;
        });

        DiscussionThreadResponse created = discussionService.createQuestion(
                10, new DiscussionQuestionRequest("AVL rotation", "How does LR rotation work?", 55), student);
        assertEquals(200, created.getId());
        assertEquals(55, created.getLectureId());
        verify(mainNotificationService).notify(eq(instructor), eq("DISCUSSION_QUESTION"), any(NotificationPayload.class));

        // Instructor and viewer listing paths
        CourseDiscussion thread = new CourseDiscussion();
        thread.setId(200);
        thread.setCourse(course);
        thread.setAuthor(student);
        thread.setTitle("AVL rotation");
        thread.setBody("How does LR rotation work?");

        CourseDiscussionReply officialReply = new CourseDiscussionReply();
        officialReply.setId(300);
        officialReply.setDiscussion(thread);
        officialReply.setAuthor(instructor);
        officialReply.setBody("Do left then right rotation.");
        officialReply.setInstructorReply(true);
        officialReply.setOfficialAnswer(false);

        when(discussionRepository.findByCourseIdAndLectureIdForInstructor(10, 55)).thenReturn(List.of(thread));
        when(discussionRepository.findUnansweredByCourseIdForInstructor(10)).thenReturn(List.of());
        when(courseDiscussionReplyRepository.findAllByDiscussionIdsForInstructor(List.of(200)))
                .thenReturn(List.of(officialReply));
        List<DiscussionThreadResponse> instByLec = discussionService.getCourseDiscussionsForInstructor(10, false, 55, instructor);
        assertEquals(1, instByLec.size());
        assertEquals(1, instByLec.get(0).getReplyCount());
        assertTrue(discussionService.getCourseDiscussionsForInstructor(10, true, null, instructor).isEmpty());

        when(discussionRepository.findVisibleUnansweredByCourseId(10)).thenReturn(List.of(thread));
        when(discussionRepository.findVisibleByCourseId(10)).thenReturn(List.of(thread));
        when(courseDiscussionReplyRepository.findVisibleByDiscussionIds(List.of(200))).thenReturn(List.of(officialReply));
        assertEquals(1, discussionService.getCourseDiscussionsForViewer(10, true, student).size());
        assertEquals(1, discussionService.getCourseDiscussionsForViewer(10, false, student).size());

        // Thread details + hidden guard for students
        when(discussionRepository.findByIdWithDetails(200)).thenReturn(Optional.of(thread));
        when(courseDiscussionReplyRepository.findVisibleByDiscussionId(200)).thenReturn(List.of(officialReply));
        assertEquals(200, discussionService.getDiscussionThread(200, student).getId());
        thread.setHidden(true);
        assertThrows(ResourceNotFoundException.class, () -> discussionService.getDiscussionThread(200, student));
        when(courseDiscussionReplyRepository.findAllByDiscussionIdForInstructor(200)).thenReturn(List.of(officialReply));
        assertTrue(discussionService.getDiscussionThread(200, instructor).isHidden());
        thread.setHidden(false);

        // Add reply + toggles
        when(courseDiscussionReplyRepository.save(any(CourseDiscussionReply.class))).thenAnswer(inv -> {
            CourseDiscussionReply r = inv.getArgument(0);
            if (r.getId() == null) r.setId(301);
            return r;
        });
        DiscussionReplyResponse replyRes = discussionService.addReply(
                200, new DiscussionReplyRequest("Do left then right.", true), instructor);
        assertTrue(replyRes.isInstructorReply());
        assertTrue(replyRes.isOfficialAnswer());
        assertTrue(thread.isAnswered());
        verify(mainNotificationService).notify(eq(student), eq("DISCUSSION_REPLY"), any(NotificationPayload.class));

        assertFalse(discussionService.toggleAnswered(200, false, instructor).isAnswered());
        assertTrue(discussionService.togglePinned(200, null, instructor).isPinned());
        when(courseDiscussionReplyRepository.findByIdWithDetails(300)).thenReturn(Optional.of(officialReply));
        assertTrue(discussionService.toggleOfficialAnswer(300, null, instructor).isOfficialAnswer());
    }

    @Test
    void testModerationAndEscalationWorkflow_CoversAllActionsAndLogs() {
        User admin = new User("Admin", "admin@olp.test", "hash", "admin");
        admin.setId(1);
        CourseDiscussion thread = new CourseDiscussion();
        thread.setId(400);
        thread.setCourse(course);
        thread.setAuthor(student);
        thread.setTitle("Original Title");
        thread.setBody("Original Body");

        CourseDiscussionReply reply = new CourseDiscussionReply();
        reply.setId(500);
        reply.setDiscussion(thread);
        reply.setAuthor(student);
        reply.setBody("Reply text");

        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(discussionRepository.findByIdWithDetails(400)).thenReturn(Optional.of(thread));
        when(discussionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(courseDiscussionReplyRepository.findAllByDiscussionIdForInstructor(400)).thenReturn(List.of());
        when(moderationLogRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findAllByRoleIgnoreCase("ADMIN")).thenReturn(List.of(admin));

        assertThrows(IllegalArgumentException.class,
                () -> discussionService.moderateDiscussion(400, new DiscussionModerationRequest("", "reason", null, null, false), instructor));
        assertThrows(IllegalArgumentException.class,
                () -> discussionService.moderateDiscussion(400, new DiscussionModerationRequest("HIDE", " ", null, null, false), instructor));
        assertThrows(IllegalArgumentException.class,
                () -> discussionService.moderateDiscussion(400, new DiscussionModerationRequest("BAN", "bad", null, null, false), instructor));

        DiscussionThreadResponse hidden = discussionService.moderateDiscussion(
                400, new DiscussionModerationRequest("HIDE", "Off topic", null, null, false), instructor);
        assertTrue(hidden.isHidden());
        assertEquals("HIDDEN", hidden.getModerationStatus());

        DiscussionThreadResponse restored = discussionService.moderateDiscussion(
                400, new DiscussionModerationRequest("RESTORE", "Fixed", null, null, false), instructor);
        assertFalse(restored.isHidden());
        assertEquals("ACTIVE", restored.getModerationStatus());

        DiscussionThreadResponse edited = discussionService.moderateDiscussion(
                400, new DiscussionModerationRequest("EDIT", "Clarify", "New Title", "New Body", false), instructor);
        assertEquals("New Title", edited.getTitle());
        assertEquals("New Body", edited.getBody());

        DiscussionThreadResponse escalated = discussionService.moderateDiscussion(
                400, new DiscussionModerationRequest("ESCALATE", "Abuse", null, null, false), instructor);
        assertTrue(escalated.isEscalatedToAdmin());
        assertEquals("ESCALATED", escalated.getModerationStatus());
        verify(mainNotificationService).notifyUsers(eq(List.of(admin)), eq("ADMIN_DISCUSSION_ESCALATION"), any());

        DiscussionThreadResponse deleted = discussionService.moderateDiscussion(
                400, new DiscussionModerationRequest("DELETE", "Spam", null, null, false), instructor);
        assertTrue(deleted.isDeleted());
        assertEquals("DELETED", deleted.getModerationStatus());

        // Reply moderation + escalation
        when(courseDiscussionReplyRepository.findByIdWithDetails(500)).thenReturn(Optional.of(reply));
        when(courseDiscussionReplyRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        assertTrue(discussionService.moderateReply(500, new DiscussionModerationRequest("HIDE", "Noise", null, null, false), instructor).isHidden());
        assertFalse(discussionService.moderateReply(500, new DiscussionModerationRequest("UNHIDE", "Ok", null, null, false), instructor).isHidden());
        assertEquals("Updated reply",
                discussionService.moderateReply(500, new DiscussionModerationRequest("EDIT", "Typo", null, "Updated reply", true), instructor).getBody());
        assertTrue(discussionService.moderateReply(500, new DiscussionModerationRequest("ESCALATE", "Harassment", null, null, false), instructor).isEscalatedToAdmin());
        assertTrue(discussionService.moderateReply(500, new DiscussionModerationRequest("DELETE", "Remove", null, null, false), instructor).isDeleted());

        // Audit logs & admin escalated logs
        DiscussionModerationLog log = new DiscussionModerationLog();
        log.setCourse(course);
        log.setDiscussion(thread);
        log.setAction("HIDE");
        when(courseRepository.findById(10)).thenReturn(Optional.of(course));
        when(moderationLogRepository.findByCourseIdOrderByCreatedAtDesc(10)).thenReturn(List.of(log));
        when(moderationLogRepository.findEscalatedLogsOrderByCreatedAtDesc()).thenReturn(List.of(log));

        List<DiscussionModerationLogResponse> courseLogs = discussionService.getCourseModerationLogs(10, instructor);
        assertEquals(1, courseLogs.size());
        assertThrows(AccessDeniedException.class, () -> discussionService.getAdminEscalatedLogs(instructor));
        assertEquals(1, discussionService.getAdminEscalatedLogs(admin).size());
    }
}
