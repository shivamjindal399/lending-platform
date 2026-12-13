package com.lending.auth.otp;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class AuthChallengeTest {

    private static final Instant CREATED = Instant.parse("2026-12-13T10:00:00Z");
    private static final Instant EXPIRES = CREATED.plusSeconds(300);

    private AuthChallenge challenge() {
        return new AuthChallenge("c1", "MOBILE_OTP", "MOBILE", "9876543210", "hash", 3, CREATED, EXPIRES);
    }

    @Test
    void validUntilJustBeforeExpiry() {
        assertThat(challenge().isExpired(EXPIRES.minusMillis(1))).isFalse();
        assertThat(challenge().isExpired(EXPIRES)).isTrue();
    }

    @Test
    void thirdWrongAttemptLocksTheChallenge() {
        AuthChallenge challenge = challenge();

        assertThat(challenge.registerFailedAttempt()).isFalse();
        assertThat(challenge.remainingAttempts()).isEqualTo(2);
        assertThat(challenge.registerFailedAttempt()).isFalse();
        assertThat(challenge.remainingAttempts()).isEqualTo(1);
        assertThat(challenge.registerFailedAttempt()).isTrue();

        assertThat(challenge.getStatus()).isEqualTo(ChallengeStatus.LOCKED);
        assertThat(challenge.remainingAttempts()).isZero();
    }

    @Test
    void newChallengeIsPending() {
        assertThat(challenge().getStatus()).isEqualTo(ChallengeStatus.PENDING);
    }
}
