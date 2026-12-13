package com.lending.kyc.provider;

import com.lending.kyc.request.KycRequestRepository;
import com.lending.kyc.request.KycRequestStep;
import com.lending.kyc.request.KycRequestStepRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Runs one step of a KYC flow and records every try in kyc_request_steps.
 * Provider steps are retried with exponential backoff, but only for transient failures,
 * and only because they are reads (search/download), so repeating them is safe.
 */
@Component
public class StepRunner {

    private static final Logger log = LoggerFactory.getLogger(StepRunner.class);

    private final KycRequestStepRepository stepRepository;
    private final KycRequestRepository requestRepository;
    private final Clock clock;

    public StepRunner(KycRequestStepRepository stepRepository, KycRequestRepository requestRepository, Clock clock) {
        this.stepRepository = stepRepository;
        this.requestRepository = requestRepository;
        this.clock = clock;
    }

    /** A provider call: retried on transient failures (timeout, 5xx) with backoff 0.5 s, 1 s, 2 s... */
    public <T> T runWithRetry(String requestId, String stepName, KycSettings settings, Supplier<T> call) {
        long backoffMs = settings.initialBackoffMs();
        for (int attempt = 1; ; attempt++) {
            Instant start = clock.instant();
            try {
                T result = call.get();
                record(requestId, stepName, attempt, start, null);
                return result;
            } catch (ProviderException e) {
                record(requestId, stepName, attempt, start, e);
                boolean canRetry = e.isTransient() && attempt < settings.maxAttempts();
                if (!canRetry) {
                    throw e;
                }
                log.info("KYC {} step {} attempt {} failed ({}), retrying in {} ms",
                        requestId, stepName, attempt, e.code(), backoffMs);
                sleep(backoffMs);
                backoffMs *= 2;
            }
        }
    }

    /** A local step (e.g. MATCH): run once, recorded for timing and visibility. */
    public <T> T runOnce(String requestId, String stepName, Supplier<T> work) {
        Instant start = clock.instant();
        T result = work.get();
        record(requestId, stepName, 1, start, null);
        return result;
    }

    private void record(String requestId, String stepName, int attempt, Instant start, ProviderException error) {
        Instant end = clock.instant();
        stepRepository.save(new KycRequestStep(requestId, stepName, attempt, error == null, start, end,
                error == null ? null : error.code(), error == null ? null : error.getMessage()));
        requestRepository.touch(requestId, end); // heartbeat: this request is alive
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProviderException("INTERRUPTED", "Interrupted while waiting to retry", false);
        }
    }
}
