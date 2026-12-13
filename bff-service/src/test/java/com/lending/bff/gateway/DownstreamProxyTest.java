package com.lending.bff.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

class DownstreamProxyTest {

    @Test
    void fillsTemplateVariables() {
        assertThat(DownstreamProxy.expand("/internal/kyc/customers/{customerId}/latest", Map.of("customerId", "c-1")))
                .isEqualTo("/internal/kyc/customers/c-1/latest");
    }

    @Test
    void encodesValuesSoTheyCannotChangeThePath() {
        assertThat(DownstreamProxy.expand("/internal/kyc/{type}/initiate", Map.of("type", "../admin")))
                .isEqualTo("/internal/kyc/..%2Fadmin/initiate");
    }

    @Test
    void keepsQueryStringOfTheTemplate() {
        assertThat(DownstreamProxy.expand("/internal/auth/initiate?authType=MOBILE_OTP", Map.of()))
                .isEqualTo("/internal/auth/initiate?authType=MOBILE_OTP");
    }

    @Test
    void missingValueIsAConfigurationError() {
        assertThatThrownBy(() -> DownstreamProxy.expand("/internal/customers/{customerId}", Map.of()))
                .isInstanceOf(IllegalStateException.class);
    }
}
