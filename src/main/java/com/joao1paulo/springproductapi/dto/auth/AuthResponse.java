package com.joao1paulo.springproductapi.dto.auth;

public record AuthResponse(
        String token,
        String tokenType,
        long expiresInSeconds,
        UserResponse user
) {
}