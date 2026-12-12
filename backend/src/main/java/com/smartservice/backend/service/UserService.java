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

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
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

        User user = userRepository.findByEmail(request.getEmail().trim().toLowerCase(java.util.Locale.ROOT))
                .orElseThrow(() ->
                        new RuntimeException("Invalid email or password"));

        if (!passwordEncoder.matches(
                request.getPassword(),
                user.getPassword()
        )) {
            throw new RuntimeException(
                    "Invalid email or password"
            );
        }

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

    private UserResponseDTO mapToDTO(User user) {

        return new UserResponseDTO(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getCreatedAt()
        );
    }
}
