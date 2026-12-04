package org.example.backend.auth.DTO;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        String role
) {}