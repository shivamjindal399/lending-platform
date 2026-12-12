package com.lending.common.security;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Service-to-service auth settings. Example for customer-service:
 *
 * <pre>
 * internal-auth:
 *   service-name: customer-service          # this service; tokens sent to us must have aud = this
 *   private-key: ${...}                      # only services that CALL others need one
 *   callers:                                 # who may call our /internal/** APIs, and what exactly
 *     kyc-service:
 *       public-key: ${KYC_SERVICE_PUBLIC_KEY}
 *       allow: ["GET /internal/customers/*", "PUT /internal/customers/*&#47;status"]
 * </pre>
 *
 * Keys are Base64 DER (private = PKCS#8, public = X.509), EC P-256.
 */
@ConfigurationProperties(prefix = "internal-auth")
public record InternalAuthProperties(
        String serviceName,
        String privateKey,
        Duration tokenTtl,
        Map<String, Caller> callers) {

    public InternalAuthProperties {
        tokenTtl = tokenTtl == null ? Duration.ofSeconds(60) : tokenTtl;
        callers = callers == null ? Map.of() : Map.copyOf(callers);
    }

    /**
     * A service allowed to call us.
     *
     * @param publicKey its public key, used to check its token signature
     * @param allow     endpoints it may call, as "METHOD /path-pattern" ("*" = any method)
     */
    public record Caller(String publicKey, List<String> allow) {

        public Caller {
            allow = allow == null ? List.of() : List.copyOf(allow);
        }
    }
}
