package com.lending.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ServiceTokenVerifierTest {

    private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final TestKeys kycKeys = TestKeys.generate();
    private final ServiceTokenIssuer kycIssuer =
            new ServiceTokenIssuer("kyc-service", kycKeys.privateKey(), Duration.ofSeconds(60), CLOCK);
    private final ServiceTokenVerifier customerVerifier = new ServiceTokenVerifier(
            "customer-service",
            Map.of("kyc-service", new InternalAuthProperties.Caller(kycKeys.publicKey(), List.of())),
            CLOCK);

    @Test
    void validTokenReturnsCallerName() {
        assertThat(customerVerifier.verify(kycIssuer.issue("customer-service"))).contains("kyc-service");
    }

    @Test
    void tokenForAnotherServiceIsRejected() {
        assertThat(customerVerifier.verify(kycIssuer.issue("auth-service"))).isEmpty();
    }

    @Test
    void expiredTokenIsRejected() {
        Clock twoMinutesAgo = Clock.fixed(NOW.minusSeconds(120), ZoneOffset.UTC);
        ServiceTokenIssuer oldIssuer =
                new ServiceTokenIssuer("kyc-service", kycKeys.privateKey(), Duration.ofSeconds(60), twoMinutesAgo);

        assertThat(customerVerifier.verify(oldIssuer.issue("customer-service"))).isEmpty();
    }

    @Test
    void tokenWithTooLongLifetimeIsRejected() {
        ServiceTokenIssuer greedyIssuer =
                new ServiceTokenIssuer("kyc-service", kycKeys.privateKey(), Duration.ofHours(1), CLOCK);

        assertThat(customerVerifier.verify(greedyIssuer.issue("customer-service"))).isEmpty();
    }

    @Test
    void tokenSignedWithUnknownKeyIsRejected() {
        ServiceTokenIssuer impostor = new ServiceTokenIssuer(
                "kyc-service", TestKeys.generate().privateKey(), Duration.ofSeconds(60), CLOCK);

        assertThat(customerVerifier.verify(impostor.issue("customer-service"))).isEmpty();
    }

    @Test
    void unknownCallerIsRejected() {
        ServiceTokenIssuer stranger = new ServiceTokenIssuer(
                "stranger-service", kycKeys.privateKey(), Duration.ofSeconds(60), CLOCK);

        assertThat(customerVerifier.verify(stranger.issue("customer-service"))).isEmpty();
    }

    @Test
    void garbageIsRejected() {
        assertThat(customerVerifier.verify("not-a-jwt")).isEmpty();
        assertThat(customerVerifier.verify("eyJhbGciOiJub25lIn0.eyJpc3MiOiJreWMtc2VydmljZSJ9.")).isEmpty();
    }
}
