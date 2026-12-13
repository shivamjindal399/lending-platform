package com.lending.auth.token;

import com.lending.auth.config.AuthProperties;
import com.lending.common.security.EcKeys;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.security.interfaces.ECPublicKey;
import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Access tokens: ES256 JWTs, 15 minutes. Claims: sub = userId, sid = sessionId.
 * The BFF verifies them locally with the public key from /.well-known/jwks.json,
 * and asks /introspect only to learn whether the session is still active.
 */
@Service
public class AccessTokenService {

    private static final String SESSION_CLAIM = "sid";
    private static final String TOKEN_USE_CLAIM = "token_use";

    private final AuthProperties.Tokens config;
    private final ECDSASigner signer;
    private final ECDSAVerifier verifier;
    private final ECKey publicJwk;
    private final Clock clock;

    public AccessTokenService(AuthProperties properties, Clock clock) {
        this.config = properties.tokens();
        this.clock = clock;
        ECPublicKey publicKey = EcKeys.publicKey(config.publicKey());
        try {
            this.signer = new ECDSASigner(EcKeys.privateKey(config.privateKey()));
            this.verifier = new ECDSAVerifier(publicKey);
        } catch (JOSEException e) {
            throw new IllegalStateException("Invalid token signing keys", e);
        }
        this.publicJwk = new ECKey.Builder(Curve.P_256, publicKey)
                .keyID(config.keyId())
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(JWSAlgorithm.ES256)
                .build();
    }

    public AccessToken issue(String userId, String sessionId) {
        return issueAt(userId, sessionId, clock.instant());
    }

    /** Also used by the dev-only endpoint to create an already-expired token for testing. */
    public AccessToken issueAt(String userId, String sessionId, Instant issuedAt) {
        Instant expiresAt = issuedAt.plus(config.accessTtl());
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(config.issuer())
                .audience(config.audience())
                .subject(userId)
                .claim(SESSION_CLAIM, sessionId)
                .claim(TOKEN_USE_CLAIM, "access")
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(expiresAt))
                .jwtID(UUID.randomUUID().toString())
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.ES256).type(JOSEObjectType.JWT).keyID(config.keyId()).build(),
                claims);
        try {
            jwt.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException("Cannot sign access token", e);
        }
        return new AccessToken(jwt.serialize(), expiresAt);
    }

    /** @return claims if signature, issuer, audience and expiry are all valid; otherwise empty */
    public Optional<AccessClaims> verify(String token) {
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.ES256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)) {
                return Optional.empty();
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            boolean valid = config.issuer().equals(claims.getIssuer())
                    && claims.getAudience().contains(config.audience())
                    && "access".equals(claims.getStringClaim(TOKEN_USE_CLAIM))
                    && claims.getExpirationTime() != null
                    && claims.getExpirationTime().toInstant().isAfter(clock.instant());
            if (!valid) {
                return Optional.empty();
            }
            return Optional.of(new AccessClaims(claims.getSubject(), claims.getStringClaim(SESSION_CLAIM),
                    claims.getExpirationTime().toInstant()));
        } catch (ParseException | JOSEException | RuntimeException e) {
            return Optional.empty();
        }
    }

    /** Public key set for verifiers (the BFF). Never contains the private key. */
    public Map<String, Object> jwks() {
        return new JWKSet(publicJwk).toJSONObject(true);
    }
}
