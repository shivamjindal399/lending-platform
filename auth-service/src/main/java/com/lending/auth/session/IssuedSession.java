package com.lending.auth.session;

import java.time.Instant;

/** A session plus the plain refresh token, which is returned to the client once and never stored. */
public record IssuedSession(String sessionId, String userId, String refreshToken, Instant refreshExpiresAt) {

    @Override
    public String toString() {
        return "IssuedSession[sessionId=" + sessionId + ", userId=" + userId + ", refreshToken=******]";
    }
}
