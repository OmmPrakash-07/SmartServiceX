package com.smartservice.backend.security;

public record UserPrincipal(Long userId, String email, String role, Integer employeeId) {
}
