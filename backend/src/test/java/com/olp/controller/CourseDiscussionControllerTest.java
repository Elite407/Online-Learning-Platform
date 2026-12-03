package com.olp.controller;

import com.olp.dto.*;
import com.olp.entity.User;
import com.olp.service.CourseDiscussionService;
import com.olp.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CourseDiscussionControllerTest {

    @Mock private CourseDiscussionService discussionService;
    @Mock private NotificationService notificationService;

    @Test
    void allInstructorAdminAndStudentEndpoints_resolveUserAndDelegate() {
        CourseDiscussionController controller = new CourseDiscussionController(discussionService, notificationService);
        User user = new User("Ada", "ada@olp.test", "h", "instructor");
        user.setId(2);
        Authentication auth = new UsernamePasswordAuthenticationToken(user, null, List.of());
        when(notificationService.resolveUser(auth)).thenReturn(user);

        DiscussionThreadResponse thread = new DiscussionThreadResponse();
        thread.setId(10);
        DiscussionReplyResponse reply = new DiscussionReplyResponse();
        reply.setId(20);
        DiscussionModerationLogResponse log = new DiscussionModerationLogResponse();

        when(discussionService.getCourseDiscussionsForInstructor(5, true, 9, user)).thenReturn(List.of(thread));
        assertEquals(1, controller.getInstructorCourseDiscussions(5, true, 9, auth).getBody().size());

        DiscussionReplyRequest replyReq = new DiscussionReplyRequest("Answer", true);
        when(discussionService.addReply(10, replyReq, user)).thenReturn(reply);
        assertEquals(HttpStatus.CREATED, controller.postInstructorReply(10, replyReq, auth).getStatusCode());

        when(discussionService.toggleAnswered(10, true, user)).thenReturn(thread);
        assertSame(thread, controller.toggleDiscussionAnswered(10, Map.of("answered", true), auth).getBody());
        when(discussionService.toggleAnswered(10, null, user)).thenReturn(thread);
        assertSame(thread, controller.toggleDiscussionAnswered(10, null, auth).getBody());

        when(discussionService.togglePinned(10, false, user)).thenReturn(thread);
        assertSame(thread, controller.toggleDiscussionPinned(10, Map.of("pinned", false), auth).getBody());

        when(discussionService.toggleOfficialAnswer(20, true, user)).thenReturn(reply);
        assertSame(reply, controller.toggleOfficialAnswer(20, Map.of("officialAnswer", true), auth).getBody());

        DiscussionModerationRequest modReq = new DiscussionModerationRequest("HIDE", "Spam", null, null, false);
        when(discussionService.moderateDiscussion(10, modReq, user)).thenReturn(thread);
        assertSame(thread, controller.moderateDiscussion(10, modReq, auth).getBody());

        when(discussionService.moderateReply(20, modReq, user)).thenReturn(reply);
        assertSame(reply, controller.moderateReply(20, modReq, auth).getBody());

        when(discussionService.getCourseModerationLogs(5, user)).thenReturn(List.of(log));
        assertEquals(1, controller.getCourseModerationLogs(5, auth).getBody().size());

        when(discussionService.getAdminEscalatedLogs(user)).thenReturn(List.of(log));
        assertEquals(1, controller.getAdminEscalatedLogs(auth).getBody().size());

        when(discussionService.getCourseDiscussionsForViewer(5, false, user)).thenReturn(List.of(thread));
        assertEquals(1, controller.getCourseDiscussions(5, false, auth).getBody().size());

        DiscussionQuestionRequest qReq = new DiscussionQuestionRequest("Title", "Body", 9);
        when(discussionService.createQuestion(5, qReq, user)).thenReturn(thread);
        assertEquals(HttpStatus.CREATED, controller.createCourseDiscussion(5, qReq, auth).getStatusCode());

        when(discussionService.getDiscussionThread(10, user)).thenReturn(thread);
        assertSame(thread, controller.getDiscussionThread(10, auth).getBody());

        assertEquals(HttpStatus.CREATED, controller.createDiscussionReply(10, replyReq, auth).getStatusCode());
    }
}
