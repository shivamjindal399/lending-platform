package com.lending.bff.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param auth   where and how access tokens are checked
 * @param cache  Redis cache lifetimes
 * @param connectTimeout TCP connect timeout for every downstream call (read timeouts are per route)
 */
@ConfigurationProperties(prefix = "bff")
public record BffProperties(Auth auth, Cache cache, Duration connectTimeout) {

    /**
     * @param baseUrl  Auth Service, for JWKS and introspection
     * @param issuer   expected "iss" of access tokens
     * @param audience expected "aud" of access tokens
     */
    public record Auth(String baseUrl, String issuer, String audience, Duration timeout) {
    }

    public record Cache(Duration routes, Duration session, Duration customer) {
    }
}
