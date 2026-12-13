package com.lending.kyc.provider;

/**
 * Per-type settings read from kyc_type_config.config (JSON), so they change without a deploy.
 *
 * @param nameMatchThreshold minimum name similarity (0..1) to accept a match
 * @param maxAttempts        tries per provider step, including the first
 * @param initialBackoffMs   wait before the 2nd try; doubles for each further try
 */
public record KycSettings(String kycType, String provider, double nameMatchThreshold, int maxAttempts,
                          long initialBackoffMs) {
}
