package com.lending.kyc.config;

import com.lending.common.crypto.AesGcmEncryptor;
import com.lending.common.security.ServiceTokenIssuer;
import com.lending.common.web.OutboundHeadersInterceptor;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class KycConfig {

    @Bean
    public AesGcmEncryptor piiEncryptor(KycProperties properties) {
        return new AesGcmEncryptor(properties.encryptionKey());
    }

    /** Calls to Customer Service carry a signed service token (aud = customer-service) and X-Request-Id. */
    @Bean
    public RestClient customerRestClient(KycProperties properties, ServiceTokenIssuer tokenIssuer) {
        return RestClient.builder()
                .baseUrl(properties.customer().baseUrl())
                .requestFactory(factory(properties.customer()))
                .requestInterceptor(new OutboundHeadersInterceptor(tokenIssuer, "customer-service"))
                .build();
    }

    /** The registry is an external system: no service token, just timeouts. */
    @Bean
    public RestClient cersaiRestClient(KycProperties properties) {
        return RestClient.builder()
                .baseUrl(properties.cersai().baseUrl())
                .requestFactory(factory(properties.cersai()))
                .build();
    }

    /** KYC runs in the background on virtual threads: cheap, and fine for blocking HTTP calls. */
    @Bean(destroyMethod = "close")
    public MdcPropagatingExecutor kycExecutor() {
        return new MdcPropagatingExecutor(Executors.newVirtualThreadPerTaskExecutor());
    }

    private static SimpleClientHttpRequestFactory factory(KycProperties.Client client) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(client.connectTimeout());
        factory.setReadTimeout(client.readTimeout());
        return factory;
    }
}
