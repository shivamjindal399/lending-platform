package com.lending.customer.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param encryptionKey Base64 AES-256 key for PAN / DOB at rest
 * @param hmacKey       Base64 key for the PAN blind index and idempotency request hashes
 * @param minAge        lending eligibility, inclusive
 * @param maxAge        lending eligibility, inclusive
 */
@ConfigurationProperties(prefix = "customer")
public record CustomerProperties(String encryptionKey, String hmacKey, int minAge, int maxAge) {
}
