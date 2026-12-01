package com.olp.controller;

import com.olp.dto.*;
import com.olp.entity.User;
import com.olp.service.AdaptiveQuizService;
import com.olp.service.QuizAttemptService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdaptiveQuizControllerTest {

    @Mock private QuizAttemptService quizAttemptService;
    @Mock private AdaptiveQuizService adaptiveQuizService;

    private StudentQuizController controller;
    private User student;
    private Authentication auth;

    @BeforeEach
    void setUp() {
        controller = new StudentQuizController(quizAttemptService);
        controller.setAdaptiveQuizService(adaptiveQuizService);
        student = new User("Alice", "alice@olp.com", "hash", "student", "active");
        student.setId(1);
        auth = new UsernamePasswordAuthenticationToken(student, null);
    }

    @Test
    void testAdaptiveEndpoints_ReturnExpectedResponses() {
        when(quizAttemptService.resolveUser(auth)).thenReturn(student);

        AdaptiveSessionResponse sessionRes = new AdaptiveSessionResponse();
        sessionRes.setSessionId(11);
        when(adaptiveQuizService.startSession(student, 50, 10)).thenReturn(sessionRes);

        AdaptiveSessionStartRequest startReq = new AdaptiveSessionStartRequest();
        startReq.setCourseId(50);
        startReq.setTargetLength(10);

        ResponseEntity<AdaptiveSessionResponse> created = controller.startAdaptiveSession(startReq, auth);
        assertEquals(201, created.getStatusCode().value());
        assertEquals(11, created.getBody().getSessionId());

        when(adaptiveQuizService.getStudentMastery(student, 50)).thenReturn(List.of(new SubtopicMasteryDto()));
        assertEquals(1, controller.getStudentMasteryMap(50, auth).getBody().size());
    }
}
