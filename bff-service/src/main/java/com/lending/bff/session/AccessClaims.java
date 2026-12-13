package com.lending.bff.session;

/** What the BFF trusts from a verified access token. */
public record AccessClaims(String userId, String sessionId) {
}
