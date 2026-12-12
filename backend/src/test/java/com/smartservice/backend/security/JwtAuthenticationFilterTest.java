package com.smartservice.backend.security;

import com.smartservice.backend.entity.Role;
import com.smartservice.backend.entity.User;
import com.smartservice.backend.repository.UserRepository;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class JwtAuthenticationFilterTest {
    @Test
    void invalidBearerIsRejectedWithoutCallingDownstream() throws Exception {
        JwtService jwt = mock(JwtService.class);
        UserRepository users = mock(UserRepository.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwt, users);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer invalid");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        when(jwt.isTokenValid("invalid")).thenReturn(false);

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void tokenRoleMustMatchCurrentDatabaseRole() throws Exception {
        JwtService jwt = mock(JwtService.class);
        UserRepository users = mock(UserRepository.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwt, users);
        User user = new User("User", "user@example.test", "hash", Role.USER);
        user.setTokenVersion(0);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        when(jwt.isTokenValid("token")).thenReturn(true);
        when(jwt.extractEmail("token")).thenReturn("user@example.test");
        when(jwt.isTokenValidForUser("token", user)).thenReturn(true);
        when(jwt.extractRole("token")).thenReturn("ADMIN");
        when(users.findByEmail("user@example.test")).thenReturn(Optional.of(user));

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        verify(chain, never()).doFilter(any(), any());
    }
}
