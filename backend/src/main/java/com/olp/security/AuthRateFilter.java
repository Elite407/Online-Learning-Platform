package com.olp.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
@Order(1)
public class AuthRateFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(AuthRateFilter.class);
    private static final int MAX_ATTEMPTS_PER_MINUTE = 30;
    private static final long WINDOW_MS = 60_000L;
    private static final DefaultRedisScript<Long> COUNT = new DefaultRedisScript<>(
        "local n=redis.call('INCR',KEYS[1]); if n==1 then redis.call('EXPIRE',KEYS[1],60) end; return n", Long.class);

    private final StringRedisTemplate redis;
    private final ConcurrentHashMap<String, WindowCounter> localCounters = new ConcurrentHashMap<>();

    @Autowired
    public AuthRateFilter(StringRedisTemplate redis) { this.redis = redis; }

    @org.springframework.beans.factory.annotation.Value("${app.auth.trusted-proxy:}")
    private String trustedProxy = "";

    private static final class WindowCounter {
        long windowStartMs;
        final AtomicInteger count = new AtomicInteger(0);
        WindowCounter(long windowStartMs) { this.windowStartMs = windowStartMs; }
    }

    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean otpRoute = path.startsWith("/api/auth/student-phone/") || path.equals("/api/auth/password-reset/send-mobile-otp")
                || path.equals("/api/auth/password-reset/reset-mobile") || path.startsWith("/api/auth/otp/") || path.endsWith("-otp") && path.startsWith("/api/auth/register/")
                || path.equals("/api/auth/password-reset/send-otp") || path.equals("/api/auth/password-reset/reset");
        return !"POST".equals(request.getMethod()) || !otpRoute;
    }

    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String client = request.getRemoteAddr();
        String forwarded = request.getHeader("X-Real-IP");
        if (!trustedProxy.isBlank() && new org.springframework.security.web.util.matcher.IpAddressMatcher(trustedProxy).matches(client)
                && forwarded != null && forwarded.matches("[0-9a-fA-F:.]{2,45}")) {
            client = forwarded;
        }
        Long count = incrementAttemptCount(client);
        if (count == null || count > MAX_ATTEMPTS_PER_MINUTE) {
            response.setHeader("Retry-After", "60");
            response.sendError(429, "Too many attempts. Try again in a minute.");
            return;
        }
        chain.doFilter(request, response);
    }

    private Long incrementAttemptCount(String client) {
        if (redis != null) {
            try {
                return redis.execute(COUNT, List.of("olp:auth:attempts:" + client));
            } catch (Exception ex) {
                log.warn("Redis unavailable for auth rate limiting; falling back to in-memory counter: {}", ex.getMessage());
            }
        }
        long now = System.currentTimeMillis();
        if (localCounters.size() > 10_000) {
            localCounters.entrySet().removeIf(e -> now - e.getValue().windowStartMs >= WINDOW_MS);
        }
        WindowCounter counter = localCounters.compute(client, (k, existing) -> {
            if (existing == null || now - existing.windowStartMs >= WINDOW_MS) {
                return new WindowCounter(now);
            }
            return existing;
        });
        return (long) counter.count.incrementAndGet();
    }
}
