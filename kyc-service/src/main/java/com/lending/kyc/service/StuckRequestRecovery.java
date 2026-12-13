package com.lending.kyc.service;

import com.lending.kyc.config.KycProperties;
import com.lending.kyc.customer.CustomerClient;
import com.lending.kyc.request.KycRequest;
import com.lending.kyc.request.KycRequestRepository;
import com.lending.kyc.request.KycStatus;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Background work lives only in memory, so a restart could leave a request IN_PROGRESS forever.
 * This job finds requests with no heartbeat for a while and runs them again.
 */
@Component
public class StuckRequestRecovery {

    private static final Logger log = LoggerFactory.getLogger(StuckRequestRecovery.class);

    private final KycRequestRepository requestRepository;
    private final CustomerClient customerClient;
    private final KycProcessor processor;
    private final KycProperties properties;
    private final Clock clock;

    public StuckRequestRecovery(KycRequestRepository requestRepository, CustomerClient customerClient,
                                KycProcessor processor, KycProperties properties, Clock clock) {
        this.requestRepository = requestRepository;
        this.customerClient = customerClient;
        this.processor = processor;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${kyc.recovery.interval:30s}", initialDelayString = "${kyc.recovery.interval:30s}")
    public void resumeStuckRequests() {
        var stale = requestRepository.findByStatusAndUpdatedAtBefore(
                KycStatus.IN_PROGRESS, clock.instant().minus(properties.recovery().staleAfter()));
        for (KycRequest request : stale) {
            try {
                log.warn("Resuming stuck KYC request {}", request.getId());
                requestRepository.touch(request.getId(), clock.instant());
                processor.submit(request.getId(), customerClient.kycProfile(request.getCustomerId()));
            } catch (RuntimeException e) {
                log.warn("Could not resume KYC request {}: {}", request.getId(), e.getMessage());
            }
        }
    }
}
