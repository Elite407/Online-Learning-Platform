package com.olp.config;

import com.olp.entity.User;
import com.olp.repository.EnrollmentRepository;
import com.olp.service.PaymentAuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentAccessEvidenceConfigTest {

    @Mock
    private EnrollmentRepository enrollments;

    @Mock
    private PaymentAuditService audit;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private HandlerInterceptor extractInterceptor() {
        PaymentAccessEvidenceConfig config = new PaymentAccessEvidenceConfig(enrollments, audit);
        InterceptorRegistry registry = mock(InterceptorRegistry.class);
        InterceptorRegistration registration = mock(InterceptorRegistration.class);
        ArgumentCaptor<HandlerInterceptor> captor = ArgumentCaptor.forClass(HandlerInterceptor.class);
        when(registry.addInterceptor(captor.capture())).thenReturn(registration);
        config.addInterceptors(registry);
        verify(registration).addPathPatterns("/api/courses/**");
        return captor.getValue();
    }

    @Test
    void afterCompletion_recordsOnlySuccessfulEnrolledStudentCourseAccess() throws Exception {
        HandlerInterceptor interceptor = extractInterceptor();
        User student = new User("Alice", "a@olp.test", "h", "student", "active");
        student.setId(11);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(student, null, List.of()));

        MockHttpServletResponse errResp = new MockHttpServletResponse();
        errResp.setStatus(400);
        MockHttpServletRequest progressReq = new MockHttpServletRequest("GET", "/api/courses/42/progress");
        interceptor.afterCompletion(progressReq, errResp, new Object(), null);
        verifyNoInteractions(enrollments, audit);

        MockHttpServletResponse okResp = new MockHttpServletResponse();
        okResp.setStatus(399);
        interceptor.afterCompletion(progressReq, okResp, new Object(), new RuntimeException("boom"));
        verifyNoInteractions(enrollments, audit);

        // Non-matching path skipped
        interceptor.afterCompletion(new MockHttpServletRequest("GET", "/api/courses/42/reviews"), okResp, new Object(), null);
        verifyNoInteractions(enrollments, audit);

        // Non-student skipped
        User instructor = new User("Bob", "b@olp.test", "h", "instructor", "active");
        instructor.setId(2);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(instructor, null, List.of()));
        interceptor.afterCompletion(progressReq, okResp, new Object(), null);
        verifyNoInteractions(enrollments, audit);

        // Student not enrolled skipped
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(student, null, List.of()));
        when(enrollments.existsByStudentIdAndCourseId(11, 42)).thenReturn(false);
        interceptor.afterCompletion(progressReq, okResp, new Object(), null);
        verify(audit, never()).record(anyString(), anyString(), any());

        // Enrolled student on progress & lectures paths recorded
        when(enrollments.existsByStudentIdAndCourseId(11, 42)).thenReturn(true);
        MockHttpServletRequest lectureReq = new MockHttpServletRequest("POST", "/api/courses/42/lectures/9");
        okResp.setStatus(200);
        interceptor.afterCompletion(progressReq, okResp, new Object(), null);
        interceptor.afterCompletion(lectureReq, okResp, new Object(), null);

        verify(audit, times(2)).record(startsWith("access-"), eq("course.access"), argThat(m -> {
            Map<?, ?> map = (Map<?, ?>) m;
            return Integer.valueOf(11).equals(map.get("studentId"))
                    && Integer.valueOf(42).equals(map.get("courseId"))
                    && Integer.valueOf(200).equals(map.get("status"));
        }));
    }
}
