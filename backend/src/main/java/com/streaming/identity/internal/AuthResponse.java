package com.streaming.identity.internal;

import java.time.Instant;

record AuthResponse(String accessToken, String tokenType, Instant expiresAt, UserResponse user) {
}
