package com.lending.bff.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lending.bff.TestTokens;
import com.lending.common.error.ApiException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AccessTokenVerifierTest {

    private final TestTokens auth = new TestTokens();
    private final AccessTokenVerifier verifier = new AccessTokenVerifier(
            new ImmutableJWKSet<>(new JWKSet(auth.publicKey())), "auth-service", "lending-app");

    @Test
    void validTokenGivesUserAndSession() {
        AccessClaims claims = verifier.verify(auth.access("u1", "s1"));

        assertThat(claims.userId()).isEqualTo("u1");
        assertThat(claims.sessionId()).isEqualTo("s1");
    }

    @Test
    void expiredTokenIsReportedAsExpired() {
        assertError(auth.expired("u1", "s1"), "TOKEN_EXPIRED");
    }

    @Test
    void tokenSignedByAnotherKeyIsInvalid() {
        assertError(new TestTokens().access("u1", "s1"), "TOKEN_INVALID");
    }

    @Test
    void tokenForAnotherAudienceIsInvalid() {
        assertError(auth.sign("u1", "s1", Instant.now(), Instant.now().plusSeconds(60), "other-app", "access"),
                "TOKEN_INVALID");
    }

    @Test
    void nonAccessTokenIsInvalid() {
        assertError(auth.sign("u1", "s1", Instant.now(), Instant.now().plusSeconds(60), "lending-app", "refresh"),
                "TOKEN_INVALID");
    }

    @Test
    void garbageIsInvalid() {
        assertError("not-a-jwt", "TOKEN_INVALID");
    }

    private void assertError(String token, String code) {
        assertThatThrownBy(() -> verifier.verify(token))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode().name()).isEqualTo(code));
    }
}
