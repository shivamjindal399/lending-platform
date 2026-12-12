package com.lending.common.security;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import tools.jackson.databind.json.JsonMapper;

/** Wires service-to-service auth from the internal-auth.* properties. */
@Configuration
@EnableConfigurationProperties(InternalAuthProperties.class)
public class CommonSecurityConfig {

    @Bean
    @ConditionalOnMissingBean
    public Clock clock() {
        return Clock.systemUTC();
    }

    /** Every service that exposes /internal/** APIs gets the filter. */
    @Bean
    @ConditionalOnProperty("internal-auth.service-name")
    public FilterRegistrationBean<ServiceTokenFilter> serviceTokenFilter(
            InternalAuthProperties props, JsonMapper jsonMapper, Clock clock) {
        ServiceTokenFilter filter = new ServiceTokenFilter(
                new ServiceTokenVerifier(props.serviceName(), props.callers(), clock),
                new CallerAccessPolicy(props.callers()),
                jsonMapper);
        FilterRegistrationBean<ServiceTokenFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return registration;
    }

    /** Only services that call other services have a private key and get an issuer. */
    @Bean
    @ConditionalOnProperty("internal-auth.private-key")
    public ServiceTokenIssuer serviceTokenIssuer(InternalAuthProperties props, Clock clock) {
        return new ServiceTokenIssuer(props.serviceName(), props.privateKey(), props.tokenTtl(), clock);
    }
}
