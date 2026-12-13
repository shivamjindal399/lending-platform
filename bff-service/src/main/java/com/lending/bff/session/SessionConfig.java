package com.lending.bff.session;

import com.lending.bff.config.BffProperties;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import java.net.URI;
import java.net.MalformedURLException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SessionConfig {

    /** Auth's public keys: fetched lazily, cached 15 min, re-fetched on an unknown key id (key rotation). */
    @Bean
    public AccessTokenVerifier accessTokenVerifier(BffProperties properties) throws MalformedURLException {
        int timeoutMs = (int) properties.auth().timeout().toMillis();
        JWKSource<SecurityContext> jwks = JWKSourceBuilder
                .create(URI.create(properties.auth().baseUrl() + "/.well-known/jwks.json").toURL(),
                        new DefaultResourceRetriever(timeoutMs, timeoutMs))
                .build();
        return new AccessTokenVerifier(jwks, properties.auth().issuer(), properties.auth().audience());
    }
}
