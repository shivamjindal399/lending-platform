package com.lending.auth.token;

import static org.assertj.core.api.Assertions.assertThat;

import com.lending.auth.TestFixtures;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AccessTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    private final AccessTokenService service =
            new AccessTokenService(TestFixtures.properties(), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void issuedTokenVerifiesWithUserAndSession() {
        AccessToken token = service.issue("user-1", "session-1");

        assertThat(token.expiresAt()).isEqualTo(NOW.plusSeconds(900));
        assertThat(service.verify(token.value()))
                .contains(new AccessClaims("user-1", "session-1", NOW.plusSeconds(900)));
    }

    @Test
    void expiredTokenIsRejected() {
        AccessToken token = service.issueAt("user-1", "session-1", NOW.minusSeconds(901));

        assertThat(service.verify(token.value())).isEmpty();
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = service.issue("user-1", "session-1").value();
        String tampered = token.substring(0, token.length() - 4) + "AAAA";

        assertThat(service.verify(tampered)).isEmpty();
    }

    @Test
    void tokenFromAnotherKeyIsRejected() {
        AccessTokenService other = new AccessTokenService(TestFixtures.properties(), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(service.verify(other.issue("user-1", "session-1").value())).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void jwksPublishesOnlyThePublicKey() {
        List<Map<String, Object>> keys = (List<Map<String, Object>>) service.jwks().get("keys");

        assertThat(keys).hasSize(1);
        assertThat(keys.getFirst())
                .containsEntry("kid", "test-key")
                .containsEntry("kty", "EC")
                .containsEntry("crv", "P-256")
                .containsKeys("x", "y")
                .doesNotContainKey("d");
    }
}
