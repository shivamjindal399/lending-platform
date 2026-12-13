package com.lending.auth.api.dto;

/** Returned by verify and refresh. Tokens appear here once and are never logged or stored in plain text. */
public record TokenResponse(
        String userId,
        String sessionId,
        boolean newUser,
        String tokenType,
        String accessToken,
        long accessTokenExpiresIn,
        String refreshToken,
        long refreshTokenExpiresIn) {

    @Override
    public String toString() {
        return "TokenResponse[userId=" + userId + ", sessionId=" + sessionId + ", tokens=******]";
    }
}
