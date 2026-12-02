package com.olp.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;

@Component
@Order(1)
public class AuthRateFilter extends OncePerRequestFilter {
    private static final DefaultRedisScript<Long> COUNT = new DefaultRedisScript<>(
        "local n=redis.call('INCR',KEYS[1]); if n==1 then redis.call('EXPIRE',KEYS[1],60) end; return n", Long.class);
    private final StringRedisTemplate redis;
    public AuthRateFilter(StringRedisTemplate redis) { this.redis = redis; }

    @org.springframework.beans.factory.annotation.Value("${app.auth.trusted-proxy:}")
    private String trustedProxy = "";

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
        Long count = redis.execute(COUNT, List.of("olp:auth:attempts:" + client));
        if (count == null || count > 30) {
            response.setHeader("Retry-After", "60");
            response.sendError(429, "Too many attempts. Try again in a minute.");
            return;
        }
        chain.doFilter(request, response);
    }
}
