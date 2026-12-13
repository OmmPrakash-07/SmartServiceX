package com.smartservice.backend.service;

import com.smartservice.backend.entity.Role;
import com.smartservice.backend.entity.User;
import com.smartservice.backend.repository.UserRepository;
import com.smartservice.backend.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserProfileServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final User user = new User("User", "user@example.test", "old-hash", Role.USER);
    private final UserService service = new UserService(users, encoder, mock(JwtService.class), mock(ComplaintService.class));

    UserProfileServiceTest() { user.setId(5L); }

    @Test void profileUpdateNormalizesEmailAndCannotChangeRole() {
        when(users.findById(5L)).thenReturn(Optional.of(user));
        when(users.saveAndFlush(user)).thenReturn(user);
        var result = service.updateProfile(5L, " New Name ", "NEW@example.test", "+1 555 555 5555");
        assertEquals("new@example.test", result.getEmail());
        assertEquals("New Name", result.getName());
        assertEquals(Role.USER, result.getRole());
        assertEquals(1, user.getTokenVersion());
    }

    @Test void rejectsDuplicateEmail() {
        when(users.findById(5L)).thenReturn(Optional.of(user));
        when(users.existsByEmail("taken@example.test")).thenReturn(true);
        assertThrows(DuplicateKeyException.class, () -> service.updateProfile(5L, "Name", "taken@example.test", null));
    }

    @Test void requiresCurrentPasswordAndInvalidatesSessionsOnChange() {
        when(users.findById(5L)).thenReturn(Optional.of(user));
        when(encoder.matches("wrong", "old-hash")).thenReturn(false);
        assertThrows(BadCredentialsException.class, () -> service.changePassword(5L, "wrong", "new-long-password"));
        when(encoder.matches("correct", "old-hash")).thenReturn(true);
        when(encoder.encode("new-long-password")).thenReturn("new-hash");
        service.changePassword(5L, "correct", "new-long-password");
        assertEquals("new-hash", user.getPassword());
        assertEquals(1, user.getTokenVersion());
    }
}
