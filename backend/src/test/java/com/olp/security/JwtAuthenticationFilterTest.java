package com.olp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.olp.entity.User;
import com.olp.repository.UserRepository;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock private JwtUtil jwtUtil;
    @Mock private UserRepository userRepository;
    @Mock private FilterChain chain;

    private JwtAuthenticationFilter filter;
    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        filter = new JwtAuthenticationFilter(jwtUtil, userRepository, mapper);
        request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer token");
        response = new MockHttpServletResponse();
        SecurityContextHolder.clearContext();
        when(jwtUtil.validateToken("token")).thenReturn(true);
        when(jwtUtil.getUserIdFromToken("token")).thenReturn(5);
        when(jwtUtil.getPurposeFromToken("token")).thenReturn("ACCESS");
        when(jwtUtil.getRoleFromToken("token")).thenReturn("student");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void givenUserWithStatus(String status) {
        User u = new User("Sam", "sam@olp.com", "hash", "student", status);
        u.setId(5);
        when(userRepository.findById(5)).thenReturn(Optional.of(u));
    }

    @Test
    void suspendedUserWithValidTokenIsRejectedWith403() throws Exception {
        givenUserWithStatus("suspended");
        filter.doFilter(request, response, chain);

        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("suspended"));
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(chain);
    }

    @Test
    void activeUserIsAuthenticatedAndChainContinues() throws Exception {
        givenUserWithStatus("active");
        filter.doFilter(request, response, chain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain).doFilter(request, response);
    }

    @Test
    void subsequentRequestsWithinTtlUseCachedIdentityWithoutExtraDatabaseQueries() throws Exception {
        givenUserWithStatus("active");

        // First request: hits database repository
        filter.doFilter(request, response, chain);
        verify(userRepository, times(1)).findById(5);

        // Second request with same user: served from cache
        MockHttpServletRequest request2 = new MockHttpServletRequest();
        request2.addHeader("Authorization", "Bearer token");
        MockHttpServletResponse response2 = new MockHttpServletResponse();
        FilterChain chain2 = mock(FilterChain.class);

        filter.doFilter(request2, response2, chain2);

        // Database lookup remains 1 because of user cache
        verify(userRepository, times(1)).findById(5);
        verify(chain2).doFilter(request2, response2);
    }
}
