package com.lending.bff.session;

import com.lending.bff.gateway.BffErrorCode;
import com.lending.common.error.ApiException;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import com.nimbusds.jwt.proc.ExpiredJWTException;
import java.text.ParseException;
import java.util.Set;

/**
 * Checks an access token locally, with no call to Auth: ES256 signature against Auth's public
 * key (from JWKS, cached by Nimbus and re-fetched when a new key id appears), issuer, audience,
 * token_use=access, and expiry. Forged or expired tokens are rejected right here.
 */
public class AccessTokenVerifier {

    private final DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();

    public AccessTokenVerifier(JWKSource<SecurityContext> jwkSource, String issuer, String audience) {
        processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.ES256, jwkSource));
        DefaultJWTClaimsVerifier<SecurityContext> claimsVerifier = new DefaultJWTClaimsVerifier<>(
                audience,
                new JWTClaimsSet.Builder().issuer(issuer).claim("token_use", "access").build(),
                Set.of("sub", "sid", "exp", "iat"));
        claimsVerifier.setMaxClockSkew(30);
        processor.setJWTClaimsSetVerifier(claimsVerifier);
    }

    public AccessClaims verify(String token) {
        try {
            JWTClaimsSet claims = processor.process(token, null);
            return new AccessClaims(claims.getSubject(), claims.getStringClaim("sid"));
        } catch (ExpiredJWTException e) {
            throw new ApiException(BffErrorCode.TOKEN_EXPIRED);
        } catch (ParseException | BadJOSEException | JOSEException e) {
            throw new ApiException(BffErrorCode.TOKEN_INVALID);
        }
    }
}
