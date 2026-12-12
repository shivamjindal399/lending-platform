package com.lending.common.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Checks a service token sent to this service. Valid only if all hold:
 * algorithm is ES256, issuer is a configured caller, signature matches that caller's public key,
 * audience is this service, token is not expired, and its lifetime is not longer than allowed
 * (a caller cannot mint itself a long-lived token).
 */
public class ServiceTokenVerifier {

    /** Tolerated clock difference between containers. */
    private static final Duration CLOCK_SKEW = Duration.ofSeconds(30);
    /** Longest lifetime we accept from any caller. */
    private static final Duration MAX_LIFETIME = Duration.ofMinutes(5);

    private final String serviceName;
    private final Map<String, JWSVerifier> verifiersByCaller = new HashMap<>();
    private final Clock clock;

    public ServiceTokenVerifier(String serviceName, Map<String, InternalAuthProperties.Caller> callers, Clock clock) {
        this.serviceName = serviceName;
        this.clock = clock;
        callers.forEach((name, caller) -> {
            try {
                verifiersByCaller.put(name, new ECDSAVerifier(EcKeys.publicKey(caller.publicKey())));
            } catch (JOSEException e) {
                throw new IllegalStateException("Invalid public key for caller " + name, e);
            }
        });
    }

    /** @return the verified caller service name, or empty if the token is not valid */
    public Optional<String> verify(String token) {
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.ES256.equals(jwt.getHeader().getAlgorithm())) {
                return Optional.empty();
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            JWSVerifier verifier = claims.getIssuer() == null ? null : verifiersByCaller.get(claims.getIssuer());
            if (verifier == null || !jwt.verify(verifier)) {
                return Optional.empty();
            }
            if (!claims.getAudience().contains(serviceName) || !isTimeValid(claims)) {
                return Optional.empty();
            }
            return Optional.of(claims.getIssuer());
        } catch (ParseException | JOSEException | RuntimeException e) {
            return Optional.empty();
        }
    }

    private boolean isTimeValid(JWTClaimsSet claims) {
        if (claims.getExpirationTime() == null || claims.getIssueTime() == null) {
            return false;
        }
        Instant now = clock.instant();
        Instant issuedAt = claims.getIssueTime().toInstant();
        Instant expiresAt = claims.getExpirationTime().toInstant();
        return expiresAt.isAfter(now.minus(CLOCK_SKEW))
                && !issuedAt.isAfter(now.plus(CLOCK_SKEW))
                && !Duration.between(issuedAt, expiresAt).minus(MAX_LIFETIME).isPositive();
    }
}
