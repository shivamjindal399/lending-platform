package com.lending.common.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Creates the short-lived token a service sends on each internal call.
 * Claims: iss = this service, aud = the one target service, exp = now + ttl (60 s by default).
 * So a leaked token only works against one service, for about a minute.
 */
public class ServiceTokenIssuer {

    private final String serviceName;
    private final ECDSASigner signer;
    private final Duration ttl;
    private final Clock clock;

    public ServiceTokenIssuer(String serviceName, String base64PrivateKey, Duration ttl, Clock clock) {
        this.serviceName = serviceName;
        this.ttl = ttl;
        this.clock = clock;
        try {
            this.signer = new ECDSASigner(EcKeys.privateKey(base64PrivateKey));
        } catch (JOSEException e) {
            throw new IllegalStateException("Cannot create token signer", e);
        }
    }

    public String issue(String audience) {
        Instant now = clock.instant();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(serviceName)
                .subject(serviceName)
                .audience(audience)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(ttl)))
                .jwtID(UUID.randomUUID().toString())
                .build();
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.ES256).type(JOSEObjectType.JWT).keyID(serviceName).build();
        SignedJWT jwt = new SignedJWT(header, claims);
        try {
            jwt.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException("Cannot sign service token", e);
        }
        return jwt.serialize();
    }
}
