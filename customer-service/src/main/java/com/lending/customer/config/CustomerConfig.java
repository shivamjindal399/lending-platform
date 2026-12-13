package com.lending.customer.config;

import com.lending.common.crypto.AesGcmEncryptor;
import com.lending.common.crypto.HmacHasher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CustomerConfig {

    @Bean
    public AesGcmEncryptor piiEncryptor(CustomerProperties properties) {
        return new AesGcmEncryptor(properties.encryptionKey());
    }

    @Bean
    public HmacHasher hmacHasher(CustomerProperties properties) {
        return new HmacHasher(properties.hmacKey());
    }
}
