package com.webapp.bidtrax.auth.dto;

public record AuthResponse(
        String accessToken,
        String tokenType,
        Long userId,
        String email,
        String displayName
) {
    public static AuthResponse bearer(String token, Long userId, String email, String displayName) {
        return new AuthResponse(token, "Bearer", userId, email, displayName);
    }
}