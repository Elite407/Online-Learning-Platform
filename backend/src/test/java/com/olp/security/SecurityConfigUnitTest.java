package com.olp.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class SecurityConfigUnitTest {

    @Test
    void passwordEncoderAndCorsConfigurationSource_configureExpectedDefaultsAndCustomOrigins() {
        SecurityConfig config = new SecurityConfig(
                mock(TraceIdFilter.class),
                mock(JwtAuthenticationFilter.class),
                mock(CustomAccessDeniedHandler.class),
                mock(CustomAuthenticationEntryPoint.class)
        );

        PasswordEncoder encoder = config.passwordEncoder();
        String hash = encoder.encode("Secret#123");
        assertTrue(encoder.matches("Secret#123", hash));
        assertFalse(encoder.matches("Wrong", hash));

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/courses");

        // Blank allowedOrigins keeps default localhost patterns only
        ReflectionTestUtils.setField(config, "allowedOrigins", "   ");
        CorsConfigurationSource defaultSource = config.corsConfigurationSource();
        CorsConfiguration defaultCors = defaultSource.getCorsConfiguration(req);
        assertNotNull(defaultCors);
        assertEquals(2, defaultCors.getAllowedOriginPatterns().size());
        assertTrue(Boolean.TRUE.equals(defaultCors.getAllowCredentials()));
        assertTrue(defaultCors.getExposedHeaders().contains("Content-Disposition"));
        assertTrue(defaultCors.getAllowedMethods().contains("PATCH"));

        // Non-blank comma-separated allowedOrigins appends trimmed non-empty origins
        ReflectionTestUtils.setField(config, "allowedOrigins", " https://app.focotech.com , , https://admin.focotech.com ");
        CorsConfiguration customCors = config.corsConfigurationSource().getCorsConfiguration(req);
        assertNotNull(customCors);
        assertEquals(4, customCors.getAllowedOriginPatterns().size());
        assertTrue(customCors.getAllowedOriginPatterns().contains("https://app.focotech.com"));
        assertTrue(customCors.getAllowedOriginPatterns().contains("https://admin.focotech.com"));
    }
}
