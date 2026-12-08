package com.library.dto.auth;

public record LoginResponse(String token, String tokenType, long expiresIn, UserSummary user) {
}
