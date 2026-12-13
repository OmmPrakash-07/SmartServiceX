package com.smartservice.backend.service;

import com.smartservice.backend.dto.LoginRequestDTO;
import com.smartservice.backend.dto.LoginResponseDTO;
import com.smartservice.backend.dto.UserCreateRequestDTO;
import com.smartservice.backend.dto.UserResponseDTO;
import com.smartservice.backend.entity.User;
import com.smartservice.backend.repository.UserRepository;
import com.smartservice.backend.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final ComplaintService complaintService;
    private final ConcurrentHashMap<String, LoginAttempt> loginAttempts = new ConcurrentHashMap<>();
    private record LoginAttempt(AtomicInteger count, long windowStart) {}

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            ComplaintService complaintService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.complaintService = complaintService;
    }

    public UserResponseDTO createUser(UserCreateRequestDTO request) {

        if (request.getRole() != null &&
                !request.getRole().name().equals("USER")) {

            throw new RuntimeException(
                    "Admin and Employee users cannot be created through public registration"
            );
        }
        String normalizedEmail = request.getEmail().trim().toLowerCase(java.util.Locale.ROOT);

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new RuntimeException("Email already registered");
        }

        String encodedPassword =
                passwordEncoder.encode(request.getPassword());

        User user = new User(
                request.getName(),
                normalizedEmail,
                encodedPassword,
                request.getRole()
        );

        User savedUser = userRepository.save(user);

        return mapToDTO(savedUser);
    }

    public LoginResponseDTO login(LoginRequestDTO request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase(java.util.Locale.ROOT);
        String attemptKey = normalizedEmail;
        long now = System.currentTimeMillis();
        LoginAttempt attempts = loginAttempts.compute(attemptKey, (key, previous) ->
                previous == null || now - previous.windowStart() >= 60_000
                        ? new LoginAttempt(new AtomicInteger(), now) : previous);
        if (attempts.count().get() >= 10) throw new org.springframework.security.authentication.LockedException("Too many login attempts. Try again later.");

        User user = userRepository.findByEmail(normalizedEmail).orElse(null);
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            attempts.count().incrementAndGet();
            throw new RuntimeException("Invalid email or password");
        }
        loginAttempts.remove(attemptKey);

        String token = jwtService.generateToken(
                user.getId(),
                user.getEmail(),
                user.getRole().name(),
                user.getTokenVersion()
        );

        return new LoginResponseDTO(
                token,
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole().name()
        );
    }

    @Transactional(readOnly = true)
    public List<UserResponseDTO> getAllUsers() {

        return userRepository.findAll()
                .stream()
                .map(this::mapToDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public UserResponseDTO getUserById(Long id) {

        User user = userRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("User not found"));

        return mapToDTO(user);
    }

    public boolean isSelf(Long id, String email) {
        return userRepository.findById(id).map(user -> user.getEmail().equals(email)).orElse(false);
    }

    public boolean isSelf(Long id, com.smartservice.backend.security.UserPrincipal principal) {
        return principal != null && id.equals(principal.userId());
    }

    @Transactional
    public UserResponseDTO updateProfile(Long userId, String name, String email, String phoneNumber) {
        try {
            User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("User not found"));
            String normalizedEmail = email.trim().toLowerCase(java.util.Locale.ROOT);
            if (!user.getEmail().equals(normalizedEmail) && userRepository.existsByEmail(normalizedEmail)) {
                throw new org.springframework.dao.DuplicateKeyException("Email already registered");
            }
            user.setName(name.trim());
            boolean emailChanged = !user.getEmail().equals(normalizedEmail);
            user.setEmail(normalizedEmail);
            user.setPhoneNumber(phoneNumber == null || phoneNumber.isBlank() ? null : phoneNumber.trim());
            if (emailChanged) user.setTokenVersion(user.getTokenVersion() + 1);
            return mapToDTO(userRepository.saveAndFlush(user));
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            throw new org.springframework.dao.DuplicateKeyException("Email already registered", ex);
        }
    }

    @Transactional
    public void changePassword(Long userId, String currentPassword, String newPassword) {
        User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("User not found"));
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new org.springframework.security.authentication.BadCredentialsException("Current password is incorrect");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
    }

    public void linkEmployee(String email, Integer employeeId) {
        complaintService.linkEmployee(email, employeeId);
    }

    private UserResponseDTO mapToDTO(User user) {

        return new UserResponseDTO(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getRole(),
                user.getCreatedAt()
        );
    }
}
