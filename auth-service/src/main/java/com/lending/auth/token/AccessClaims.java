package com.lending.auth.token;

import java.time.Instant;

/** What a valid access token tells us: who (user), which login (session), until when. */
public record AccessClaims(String userId, String sessionId, Instant expiresAt) {
}
