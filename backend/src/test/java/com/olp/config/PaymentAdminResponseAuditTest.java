package com.olp.config;

import com.olp.service.PaymentAuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentAdminResponseAuditTest {

    @Mock
    private PaymentAuditService audit;

    @AfterEach
    void resetRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    public static class SamplePojo {
        private Integer paymentId;
        private String reference;
        private String longText;
        private Object extra = new Object();

        public SamplePojo(Integer paymentId, String reference, String longText) {
            this.paymentId = paymentId;
            this.reference = reference;
            this.longText = longText;
        }

        public Integer getPaymentId() { return paymentId; }
        public String getReference() { return reference; }
        public String getLongText() { return longText; }
        public Object getExtra() { return extra; }
    }

    @Test
    void beforeBodyWrite_extractsSubjectIdentifiersFromMapAndPojoRespectingLengthBoundary() throws Exception {
        PaymentAdminResponseAudit advice = new PaymentAdminResponseAudit(audit);
        MethodParameter param = mock(MethodParameter.class);
        ServerHttpRequest req = mock(ServerHttpRequest.class);
        ServerHttpResponse resp = mock(ServerHttpResponse.class);

        assertTrue(advice.supports(param, StringHttpMessageConverter.class));

        // No request context -> no audit
        Map<String, Object> body = Map.of("orderId", "ORD-1", "id", 55);
        assertSame(body, advice.beforeBodyWrite(body, param, MediaType.APPLICATION_JSON, StringHttpMessageConverter.class, req, resp));
        verifyNoInteractions(audit);

        // Request context without paymentAuditId -> no audit
        MockHttpServletRequest servletReq = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(servletReq));
        advice.beforeBodyWrite(body, param, MediaType.APPLICATION_JSON, StringHttpMessageConverter.class, req, resp);
        verifyNoInteractions(audit);

        // With paymentAuditId + Map body (filters >128 char strings, keeps <=128)
        servletReq.setAttribute("paymentAuditId", "adm-1");
        servletReq.setAttribute("paymentAuditActor", 9);
        Map<String, Object> mapBody = Map.of(
                "orderId", "ORD-1",
                "refundId", "x".repeat(128),
                "utrNumber", "y".repeat(129),
                "accountId", 77
        );
        advice.beforeBodyWrite(mapBody, param, MediaType.APPLICATION_JSON, StringHttpMessageConverter.class, req, resp);
        verify(audit).record(eq("adm-1-subject"), eq("admin.payment.subject"), argThat(payload -> {
            @SuppressWarnings("unchecked")
            Map<String, Object> subject = (Map<String, Object>) payload.get("subject");
            return "ORD-1".equals(subject.get("orderId"))
                    && subject.containsKey("refundId")
                    && !subject.containsKey("utrNumber")
                    && Integer.valueOf(77).equals(subject.get("accountId"));
        }));

        // Bean POJO body extraction via BeanWrapperImpl
        SamplePojo pojo = new SamplePojo(44, "REF-44", "ignored");
        assertSame(pojo, advice.beforeBodyWrite(pojo, param, MediaType.APPLICATION_JSON, StringHttpMessageConverter.class, req, resp));
        verify(audit).record(eq("adm-1-subject"), eq("admin.payment.subject"), argThat(payload -> {
            @SuppressWarnings("unchecked")
            Map<String, Object> subject = (Map<String, Object>) payload.get("subject");
            return Integer.valueOf(44).equals(subject.get("paymentId"))
                    && "REF-44".equals(subject.get("reference"));
        }));
    }
}
