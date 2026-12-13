package com.lending.kyc.provider;

import com.lending.common.crypto.AesGcmEncryptor;
import java.time.Clock;
import org.springframework.stereotype.Component;

/** Saves every provider request/response, encrypted, for regulatory audit. */
@Component
public class ProviderCallAuditor {

    private final ProviderCallRepository repository;
    private final AesGcmEncryptor encryptor;
    private final Clock clock;

    public ProviderCallAuditor(ProviderCallRepository repository, AesGcmEncryptor encryptor, Clock clock) {
        this.repository = repository;
        this.encryptor = encryptor;
        this.clock = clock;
    }

    public void record(String requestId, String provider, String operation, String requestJson, String responseBody,
                       Integer httpStatus, String outcome, long latencyMs) {
        repository.save(new ProviderCall(requestId, provider, operation, encryptor.encrypt(requestJson),
                encryptor.encrypt(responseBody), httpStatus, outcome, latencyMs, clock.instant()));
    }
}
