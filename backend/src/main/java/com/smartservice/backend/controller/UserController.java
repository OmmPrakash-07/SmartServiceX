package com.smartservice.backend.controller;

import com.smartservice.backend.dto.LoginRequestDTO;
import com.smartservice.backend.dto.LoginResponseDTO;
import com.smartservice.backend.dto.UserCreateRequestDTO;
import com.smartservice.backend.dto.UserResponseDTO;
import com.smartservice.backend.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import org.springframework.security.core.Authentication;
import com.smartservice.backend.security.UserPrincipal;

@RestController
@RequestMapping("/api/users")
public class UserController {

    public record ProfileUpdateRequest(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 120) String name,
            @jakarta.validation.constraints.Email @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 255) String email,
            @jakarta.validation.constraints.Pattern(regexp = "^$|^[+0-9() .-]{7,32}$", message = "Invalid phone number") String phoneNumber) {}
    public record PasswordChangeRequest(@jakarta.validation.constraints.NotBlank String currentPassword,
            @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(min = 12, max = 128) String newPassword) {}

    public record EmployeeLinkRequest(@jakarta.validation.constraints.NotNull Integer employeeId) {}

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping
    public ResponseEntity<UserResponseDTO> createUser(
            @Valid @RequestBody UserCreateRequestDTO request
    ) {

        UserResponseDTO createdUser =
                userService.createUser(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(createdUser);
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDTO> login(
            @Valid @RequestBody LoginRequestDTO request
    ) {

        return ResponseEntity.ok(
                userService.login(request)
        );
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UserResponseDTO>> getAllUsers() {

        return ResponseEntity.ok(
                userService.getAllUsers()
        );
    }

    @PutMapping("/{id}/employee-link")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> linkEmployee(@PathVariable Long id, @Valid @RequestBody EmployeeLinkRequest request) {
        UserResponseDTO account = userService.getUserById(id);
        userService.linkEmployee(account.getEmail(), request.employeeId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or @userService.isSelf(#id, principal)")
    public ResponseEntity<UserResponseDTO> getUserById(
            @PathVariable Long id
    ) {

        return ResponseEntity.ok(
                userService.getUserById(id)
        );
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponseDTO> getMyProfile(Authentication authentication) {
        return ResponseEntity.ok(userService.getUserById(((UserPrincipal) authentication.getPrincipal()).userId()));
    }

    @PutMapping("/me")
    public ResponseEntity<UserResponseDTO> updateMyProfile(Authentication authentication, @Valid @RequestBody ProfileUpdateRequest request) {
        return ResponseEntity.ok(userService.updateProfile(((UserPrincipal) authentication.getPrincipal()).userId(), request.name(), request.email(), request.phoneNumber()));
    }

    @PutMapping("/me/password")
    public ResponseEntity<Void> changeMyPassword(Authentication authentication, @Valid @RequestBody PasswordChangeRequest request) {
        userService.changePassword(((UserPrincipal) authentication.getPrincipal()).userId(), request.currentPassword(), request.newPassword());
        return ResponseEntity.noContent().build();
    }

}
