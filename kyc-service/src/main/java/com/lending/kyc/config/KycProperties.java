package com.lending.kyc.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param encryptionKey Base64 AES-256 key for provider payloads and extracted data
 * @param customer      Customer Service client settings
 * @param cersai        CKYC registry client settings
 * @param recovery      how old an IN_PROGRESS request must be before it is treated as abandoned
 */
@ConfigurationProperties(prefix = "kyc")
public record KycProperties(String encryptionKey, Client customer, Client cersai, Recovery recovery) {

    public record Client(String baseUrl, Duration connectTimeout, Duration readTimeout) {
    }

    public record Recovery(Duration staleAfter) {
    }
}
