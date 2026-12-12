package com.lending.common.security;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Service-to-service auth settings.
 *
 * <pre>
 * internal-auth:
 *   self-token: ${SERVICE_TOKEN}          # token this service sends on its outbound internal calls
 *   callers:                              # who may call this service's /internal/** APIs
 *     bff-service: ${BFF_SERVICE_TOKEN}
 *     kyc-service: ${KYC_SERVICE_TOKEN}
 * </pre>
 */
@ConfigurationProperties(prefix = "internal-auth")
public record InternalAuthProperties(String selfToken, Map<String, String> callers) {

    public InternalAuthProperties {
        callers = callers == null ? Map.of() : Map.copyOf(callers);
    }
}
