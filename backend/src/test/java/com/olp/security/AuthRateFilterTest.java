package com.olp.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthRateFilterTest {

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private FilterChain chain;

    private AuthRateFilter filter;

    @BeforeEach
    void setUp() {
        filter = new AuthRateFilter(redis);
    }

    @Test
    void shouldNotFilter_filtersOnlyPostOtpRoutes() {
        MockHttpServletRequest getOtp = new MockHttpServletRequest("GET", "/api/auth/otp/send");
        assertTrue(filter.shouldNotFilter(getOtp));

        MockHttpServletRequest nonOtpPost = new MockHttpServletRequest("POST", "/api/auth/login");
        assertTrue(filter.shouldNotFilter(nonOtpPost));

        for (String path : List.of(
                "/api/auth/student-phone/send",
                "/api/auth/password-reset/send-mobile-otp",
                "/api/auth/password-reset/reset-mobile",
                "/api/auth/otp/verify",
                "/api/auth/register/send-otp",
                "/api/auth/password-reset/send-otp",
                "/api/auth/password-reset/reset"
        )) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/ctx" + path);
            req.setContextPath("/ctx");
            assertFalse(filter.shouldNotFilter(req), "Expected filter to apply to " + path);
        }

        // -otp suffix outside /api/auth/register/ is not matched
        MockHttpServletRequest otherOtp = new MockHttpServletRequest("POST", "/api/other/send-otp");
        assertTrue(filter.shouldNotFilter(otherOtp));
    }

    @Test
    @SuppressWarnings("unchecked")
    void doFilterInternal_enforces30ThresholdAndTrustedProxyHeader() throws Exception {
        ReflectionTestUtils.setField(filter, "trustedProxy", "10.0.0.0/8");

        // Trusted proxy uses validated X-Real-IP and allows count == 30 boundary
        MockHttpServletRequest trustedReq = new MockHttpServletRequest("POST", "/api/auth/otp/send");
        trustedReq.setRemoteAddr("10.1.2.3");
        trustedReq.addHeader("X-Real-IP", "203.0.113.5");
        MockHttpServletResponse okResp = new MockHttpServletResponse();

        when(redis.execute(any(RedisScript.class), eq(List.of("olp:auth:attempts:203.0.113.5")))).thenReturn(30L);
        filter.doFilterInternal(trustedReq, okResp, chain);
        verify(chain).doFilter(trustedReq, okResp);
        assertEquals(200, okResp.getStatus());

        // Count == 31 triggers 429 + Retry-After header and stops chain
        MockHttpServletResponse blockedResp = new MockHttpServletResponse();
        when(redis.execute(any(RedisScript.class), eq(List.of("olp:auth:attempts:203.0.113.5")))).thenReturn(31L);
        filter.doFilterInternal(trustedReq, blockedResp, chain);
        assertEquals(429, blockedResp.getStatus());
        assertEquals("60", blockedResp.getHeader("Retry-After"));
        verifyNoMoreInteractions(chain);

        // Untrusted remoteAddr ignores X-Real-IP; null Redis result also returns 429
        MockHttpServletRequest untrustedReq = new MockHttpServletRequest("POST", "/api/auth/otp/send");
        untrustedReq.setRemoteAddr("192.168.1.9");
        untrustedReq.addHeader("X-Real-IP", "203.0.113.5");
        MockHttpServletResponse nullCountResp = new MockHttpServletResponse();
        when(redis.execute(any(RedisScript.class), eq(List.of("olp:auth:attempts:192.168.1.9")))).thenReturn(null);
        filter.doFilterInternal(untrustedReq, nullCountResp, chain);
        assertEquals(429, nullCountResp.getStatus());
    }

    @Test
    @SuppressWarnings("unchecked")
    void fallsBackToInMemoryLimiterWhenRedisIsUnavailable() throws Exception {
        StringRedisTemplate localRedis = mock(StringRedisTemplate.class);
        when(localRedis.execute(any(RedisScript.class), anyList()))
                .thenThrow(new RedisConnectionFailureException("Cannot connect to localhost:6379"));

        AuthRateFilter localFilter = new AuthRateFilter(localRedis);
        FilterChain localChain = mock(FilterChain.class);

        for (int i = 0; i < 30; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/otp/send");
            req.setRemoteAddr("10.0.0.1");
            MockHttpServletResponse res = new MockHttpServletResponse();
            localFilter.doFilter(req, res, localChain);
            assertEquals(200, res.getStatus());
        }
        verify(localChain, times(30)).doFilter(any(), any());

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/auth/otp/send");
        blockedReq.setRemoteAddr("10.0.0.1");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        localFilter.doFilter(blockedReq, blockedRes, localChain);
        assertEquals(429, blockedRes.getStatus());
    }
}
