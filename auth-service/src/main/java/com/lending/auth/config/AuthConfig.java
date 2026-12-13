package com.lending.auth.config;

import com.lending.common.crypto.HmacHasher;
import java.security.SecureRandom;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class AuthConfig {

    /** One-way hashes for OTPs and refresh tokens. */
    @Bean
    public HmacHasher hmacHasher(AuthProperties properties) {
        return new HmacHasher(properties.hmacKey());
    }

    @Bean
    public SecureRandom secureRandom() {
        return new SecureRandom();
    }

    /** HTTP client for the SMS gateway, with timeouts (every outbound call must have one). */
    @Bean
    public RestClient smsRestClient(AuthProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.sms().connectTimeout());
        factory.setReadTimeout(properties.sms().readTimeout());
        return RestClient.builder()
                .baseUrl(properties.sms().baseUrl())
                .requestFactory(factory)
                .build();
    }
}
