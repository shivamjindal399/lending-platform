package com.lending.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CallerAccessPolicyTest {

    private final CallerAccessPolicy policy = new CallerAccessPolicy(Map.of(
            "bff-service", new InternalAuthProperties.Caller("key", List.of("* /internal/**")),
            "kyc-service", new InternalAuthProperties.Caller("key", List.of(
                    "GET /internal/customers/*",
                    "PUT /internal/customers/*/status"))));

    @Test
    void wildcardCallerMayUseAnyInternalEndpoint() {
        assertThat(policy.isAllowed("bff-service", "PATCH", "/internal/customers/42")).isTrue();
    }

    @Test
    void restrictedCallerMayUseOnlyListedEndpoints() {
        assertThat(policy.isAllowed("kyc-service", "GET", "/internal/customers/42")).isTrue();
        assertThat(policy.isAllowed("kyc-service", "PUT", "/internal/customers/42/status")).isTrue();

        assertThat(policy.isAllowed("kyc-service", "PATCH", "/internal/customers/42")).isFalse();
        assertThat(policy.isAllowed("kyc-service", "GET", "/internal/customers/by-user/7")).isFalse();
    }

    @Test
    void unknownCallerHasNoAccess() {
        assertThat(policy.isAllowed("auth-service", "GET", "/internal/customers/42")).isFalse();
    }
}
