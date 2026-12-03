package com.olp.config;

import com.olp.entity.User;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentAdminAuditConfigTest {

    @Mock
    private PaymentAuditService audit;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private HandlerInterceptor extractInterceptor() {
        PaymentAdminAuditConfig config = new PaymentAdminAuditConfig(audit);
        InterceptorRegistry registry = mock(InterceptorRegistry.class);
        InterceptorRegistration registration = mock(InterceptorRegistration.class);
        ArgumentCaptor<HandlerInterceptor> captor = ArgumentCaptor.forClass(HandlerInterceptor.class);
        when(registry.addInterceptor(captor.capture())).thenReturn(registration);
        config.addInterceptors(registry);
        verify(registration).addPathPatterns("/api/**");
        return captor.getValue();
    }

    @Test
    void preHandleAndAfterCompletion_recordAdminActionsAndOutcomesWithoutRecordingNonAdmins() throws Exception {
        HandlerInterceptor interceptor = extractInterceptor();

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/admin/refunds");
        MockHttpServletResponse resp = new MockHttpServletResponse();

        // Unauthenticated or non-admin skips audit
        User student = new User("Stu", "s@olp.test", "h", "student", "active");
        student.setId(5);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(student, null, List.of()));
        assertTrue(interceptor.preHandle(req, resp, new Object()));
        assertNull(req.getAttribute("paymentAuditId"));
        interceptor.afterCompletion(req, resp, new Object(), null);
        verifyNoInteractions(audit);

        // Admin preHandle records requested action + sets attributes
        User admin = new User("Admin", "adm@olp.test", "h", "admin", "active");
        admin.setId(1);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null, List.of()));
        assertTrue(interceptor.preHandle(req, resp, new Object()));
        String auditId = (String) req.getAttribute("paymentAuditId");
        assertNotNull(auditId);
        assertEquals(1, req.getAttribute("paymentAuditActor"));
        verify(audit).record(eq(auditId), eq("admin.payment.action"), argThat(m -> "requested".equals(m.get("phase"))));

        // Outcome succeeded when status < 400 and no exception (399 boundary)
        resp.setStatus(399);
        interceptor.afterCompletion(req, resp, new Object(), null);
        verify(audit).record(eq(auditId + "-result"), eq("admin.payment.outcome"),
                argThat(m -> "succeeded".equals(m.get("outcome")) && Integer.valueOf(399).equals(m.get("httpStatus"))));

        // Outcome failed when status == 400 or exception != null
        resp.setStatus(400);
        interceptor.afterCompletion(req, resp, new Object(), null);
        resp.setStatus(200);
        interceptor.afterCompletion(req, resp, new Object(), new IllegalStateException("err"));
        verify(audit, times(2)).record(eq(auditId + "-result"), eq("admin.payment.outcome"),
                argThat(m -> "failed".equals(m.get("outcome"))));
    }
}
