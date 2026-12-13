package com.lending.kyc.service;

import com.lending.common.crypto.AesGcmEncryptor;
import com.lending.common.error.ApiException;
import com.lending.kyc.flow.KycOutcome;
import com.lending.kyc.outbox.CustomerStatusEvent;
import com.lending.kyc.outbox.OutboxService;
import com.lending.kyc.request.KycDocument;
import com.lending.kyc.request.KycDocumentRepository;
import com.lending.kyc.request.KycErrorCode;
import com.lending.kyc.request.KycRequest;
import com.lending.kyc.request.KycRequestRepository;
import com.lending.kyc.request.KycResult;
import com.lending.kyc.request.KycResultRepository;
import com.lending.kyc.request.KycStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * The two state changes of a KYC request. Each one writes the request AND its outbox event
 * in one transaction, so the customer status can never get out of step with KYC.
 */
@Service
public class KycRequestStore {

    private final KycRequestRepository requestRepository;
    private final KycResultRepository resultRepository;
    private final KycDocumentRepository documentRepository;
    private final OutboxService outbox;
    private final AesGcmEncryptor encryptor;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public KycRequestStore(KycRequestRepository requestRepository, KycResultRepository resultRepository,
                           KycDocumentRepository documentRepository, OutboxService outbox, AesGcmEncryptor encryptor,
                           JsonMapper jsonMapper, Clock clock) {
        this.requestRepository = requestRepository;
        this.resultRepository = resultRepository;
        this.documentRepository = documentRepository;
        this.outbox = outbox;
        this.encryptor = encryptor;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    /** New IN_PROGRESS request + "customer is KYC_PENDING" event. */
    @Transactional
    public KycRequest create(String customerId, String kycType) {
        if (requestRepository.existsByCustomerIdAndStatus(customerId, KycStatus.IN_PROGRESS)) {
            throw new ApiException(KycErrorCode.KYC_ALREADY_IN_PROGRESS);
        }
        KycRequest request = new KycRequest(UUID.randomUUID().toString(), customerId, kycType, clock.instant());
        try {
            requestRepository.saveAndFlush(request); // UNIQUE(active_customer_id) stops a racing duplicate here
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(KycErrorCode.KYC_ALREADY_IN_PROGRESS);
        }
        outbox.customerStatusChanged(customerId, "KYC_PENDING", kycType + " verification started", null);
        return request;
    }

    /** Final status + result + documents + the matching customer status event. */
    @Transactional
    public void complete(String requestId, KycOutcome outcome) {
        KycRequest request = requestRepository.findById(requestId).orElseThrow();
        if (request.getStatus() != KycStatus.IN_PROGRESS) {
            return; // already completed (e.g. by a recovery run)
        }
        Instant now = clock.instant();
        request.complete(outcome.status(), outcome.failureCode(), outcome.failureReason(), now);

        resultRepository.save(new KycResult(requestId, outcome.status().name(), outcome.referenceNumber(),
                outcome.matchScores() == null ? null : jsonMapper.writeValueAsString(outcome.matchScores()),
                outcome.extractedData() == null ? null
                        : encryptor.encrypt(jsonMapper.writeValueAsString(outcome.extractedData())),
                now));
        outcome.documents().forEach(d -> documentRepository.save(
                new KycDocument(UUID.randomUUID().toString(), requestId, d.type(), d.storageRef(), now)));

        switch (outcome.status()) {
            case VERIFIED -> outbox.customerStatusChanged(request.getCustomerId(), "KYC_VERIFIED",
                    request.getKycType() + " verified", CustomerStatusEvent.from(outcome.address()));
            case REJECTED -> outbox.customerStatusChanged(request.getCustomerId(), "KYC_REJECTED",
                    outcome.failureCode(), null);
            // Not the customer's fault: put them back to REGISTERED so they can simply try again.
            case FAILED -> outbox.customerStatusChanged(request.getCustomerId(), "REGISTERED",
                    "KYC could not be completed: " + outcome.failureCode(), null);
            case IN_PROGRESS -> throw new IllegalStateException("Outcome must be final");
        }
    }
}
