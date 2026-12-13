package com.lending.auth.method;

import java.time.Instant;

public record InitiateResult(String challengeId, Instant expiresAt, long resendAfterSeconds) {
}
