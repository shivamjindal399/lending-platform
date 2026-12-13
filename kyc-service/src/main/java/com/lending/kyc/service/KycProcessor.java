package com.lending.kyc.service;

import com.lending.kyc.config.MdcPropagatingExecutor;
import com.lending.kyc.customer.CustomerProfile;
import com.lending.kyc.flow.KycContext;
import com.lending.kyc.flow.KycFlowRegistry;
import com.lending.kyc.flow.KycOutcome;
import com.lending.kyc.outbox.OutboxRelay;
import com.lending.kyc.provider.KycSettingsService;
import com.lending.kyc.provider.ProviderException;
import com.lending.kyc.request.KycRequest;
import com.lending.kyc.request.KycRequestRepository;
import com.lending.kyc.request.KycStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Runs a KYC request in the background: initiate returns at once with IN_PROGRESS and the
 * client polls. Whatever happens, the request ends in VERIFIED, REJECTED or FAILED.
 */
@Component
public class KycProcessor {

    private static final Logger log = LoggerFactory.getLogger(KycProcessor.class);

    private final KycRequestRepository requestRepository;
    private final KycFlowRegistry flows;
    private final KycSettingsService settingsService;
    private final KycRequestStore store;
    private final OutboxRelay outboxRelay;
    private final MdcPropagatingExecutor executor;

    public KycProcessor(KycRequestRepository requestRepository, KycFlowRegistry flows,
                        KycSettingsService settingsService, KycRequestStore store, OutboxRelay outboxRelay,
                        MdcPropagatingExecutor executor) {
        this.requestRepository = requestRepository;
        this.flows = flows;
        this.settingsService = settingsService;
        this.store = store;
        this.outboxRelay = outboxRelay;
        this.executor = executor;
    }

    public void submit(String requestId, CustomerProfile customer) {
        executor.execute(() -> process(requestId, customer));
    }

    void process(String requestId, CustomerProfile customer) {
        KycRequest request = requestRepository.findById(requestId).orElse(null);
        if (request == null || request.getStatus() != KycStatus.IN_PROGRESS) {
            return;
        }
        KycOutcome outcome;
        try {
            outcome = flows.get(request.getKycType()).execute(
                    new KycContext(requestId, customer, settingsService.enabledSettings(request.getKycType())));
        } catch (ProviderException e) {
            outcome = KycOutcome.failed(e.isTransient() ? "REGISTRY_UNAVAILABLE" : e.code(), e.getMessage());
        } catch (RuntimeException e) {
            log.error("KYC request {} crashed", requestId, e);
            outcome = KycOutcome.failed("INTERNAL_ERROR", "Unexpected error during verification");
        }
        store.complete(requestId, outcome);
        log.info("KYC request {} finished: {} {}", requestId, outcome.status(),
                outcome.failureCode() == null ? "" : outcome.failureCode());
        outboxRelay.relayNow(); // tell Customer Service now instead of waiting for the next poll
    }
}
