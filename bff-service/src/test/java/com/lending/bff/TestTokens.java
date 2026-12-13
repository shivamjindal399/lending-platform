package com.lending.bff;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/** Plays Auth Service: an EC key, its JWKS, and access tokens signed like Auth signs them. */
public final class TestTokens {

    private final ECKey key;

    public TestTokens() {
        try {
            key = new ECKeyGenerator(Curve.P_256).keyID("test-key").generate();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public String jwks() {
        return new JWKSet(key.toPublicJWK()).toString();
    }

    public String access(String userId, String sessionId) {
        return sign(userId, sessionId, Instant.now(), Instant.now().plusSeconds(900), "lending-app", "access");
    }

    public String expired(String userId, String sessionId) {
        return sign(userId, sessionId, Instant.now().minusSeconds(1000), Instant.now().minusSeconds(100),
                "lending-app", "access");
    }

    public String sign(String userId, String sessionId, Instant issuedAt, Instant expiresAt, String audience,
                       String tokenUse) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer("auth-service").audience(audience).subject(userId)
                    .claim("sid", sessionId).claim("token_use", tokenUse)
                    .jwtID(UUID.randomUUID().toString())
                    .issueTime(Date.from(issuedAt)).expirationTime(Date.from(expiresAt))
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(key.getKeyID()).build(),
                    claims);
            jwt.sign(new ECDSASigner(key));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public ECKey publicKey() {
        return key.toPublicJWK();
    }
}
