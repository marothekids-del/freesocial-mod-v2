package com.freesocial.auth;

import java.time.Instant;

public record AuthSession(
        String accessToken, String refreshToken, String userId, String email, boolean emailVerified, long expiresAtEpochSeconds) {
    public boolean isExpired() { return Instant.now().getEpochSecond() >= (expiresAtEpochSeconds - 30); }
}
