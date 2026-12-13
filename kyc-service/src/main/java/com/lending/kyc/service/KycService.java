package com.lending.kyc.service;

import com.lending.common.error.ApiException;
import com.lending.kyc.api.dto.KycRequestResponse;
import com.lending.kyc.customer.CustomerProfile;
import com.lending.kyc.customer.CustomerCallException;
import com.lending.kyc.customer.CustomerClient;
import com.lending.kyc.flow.KycFlowRegistry;
import com.lending.kyc.provider.KycSettingsService;
import com.lending.kyc.request.KycErrorCode;
import com.lending.kyc.request.KycRequest;
import com.lending.kyc.request.KycRequestRepository;
import com.lending.kyc.request.KycRequestStepRepository;
import com.lending.kyc.request.KycResult;
import com.lending.kyc.request.KycResultRepository;
import com.lending.common.error.CommonErrorCode;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.core.type.TypeReference;

@Service
public class KycService {

    private static final Logger log = LoggerFactory.getLogger(KycService.class);

    private final KycSettingsService settingsService;
    private final KycFlowRegistry flows;
    private final CustomerClient customerClient;
    private final KycRequestStore store;
    private final KycProcessor processor;
    private final KycRequestRepository requestRepository;
    private final KycRequestStepRepository stepRepository;
    private final KycResultRepository resultRepository;
    private final JsonMapper jsonMapper;

    public KycService(KycSettingsService settingsService, KycFlowRegistry flows, CustomerClient customerClient,
                      KycRequestStore store, KycProcessor processor, KycRequestRepository requestRepository,
                      KycRequestStepRepository stepRepository, KycResultRepository resultRepository,
                      JsonMapper jsonMapper) {
        this.settingsService = settingsService;
        this.flows = flows;
        this.customerClient = customerClient;
        this.store = store;
        this.processor = processor;
        this.requestRepository = requestRepository;
        this.stepRepository = stepRepository;
        this.resultRepository = resultRepository;
        this.jsonMapper = jsonMapper;
    }

    /**
     * Fast part only: validate, store the request, hand it to the background processor.
     * The slow registry calls happen after this returns.
     */
    public KycRequestResponse initiate(String type, String customerId) {
        String kycType = type.toUpperCase(Locale.ROOT);
        settingsService.enabledSettings(kycType); // type exists and is switched on
        flows.get(kycType);                       // and has an implementation

        CustomerProfile customer;
        try {
            customer = customerClient.kycProfile(customerId);
        } catch (CustomerCallException e) {
            log.warn("Could not load KYC profile of customer {}: {}", customerId, e.getMessage());
            throw new ApiException(CommonErrorCode.DOWNSTREAM_ERROR, "Could not load customer profile");
        }
        switch (customer.status()) {
            case "REGISTERED", "KYC_REJECTED" -> { }
            case "KYC_PENDING" -> throw new ApiException(KycErrorCode.KYC_ALREADY_IN_PROGRESS);
            case "KYC_VERIFIED" -> throw new ApiException(KycErrorCode.KYC_ALREADY_VERIFIED);
            default -> throw new ApiException(KycErrorCode.CUSTOMER_NOT_ELIGIBLE_FOR_KYC);
        }

        KycRequest request = store.create(customerId, kycType); // committed when this returns
        processor.submit(request.getId(), customer);
        return toResponse(request, false);
    }

    @Transactional(readOnly = true)
    public KycRequestResponse get(String requestId) {
        return toResponse(load(requestId), true);
    }

    @Transactional(readOnly = true)
    public KycRequestResponse latest(String customerId) {
        return requestRepository.findFirstByCustomerIdOrderByCreatedAtDesc(customerId)
                .map(r -> toResponse(r, true))
                .orElseThrow(() -> new ApiException(KycErrorCode.KYC_REQUEST_NOT_FOUND, "No KYC attempt yet"));
    }

    @Transactional(readOnly = true)
    public List<KycRequestResponse> history(String customerId) {
        return requestRepository.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
                .map(r -> toResponse(r, false)).toList();
    }

    private KycRequest load(String requestId) {
        return requestRepository.findById(requestId)
                .orElseThrow(() -> new ApiException(KycErrorCode.KYC_REQUEST_NOT_FOUND));
    }

    private KycRequestResponse toResponse(KycRequest r, boolean withDetails) {
        KycRequestResponse.Result result = resultRepository.findById(r.getId()).map(this::toResult).orElse(null);
        List<KycRequestResponse.Step> steps = withDetails
                ? stepRepository.findByRequestIdOrderByIdAsc(r.getId()).stream()
                        .map(s -> new KycRequestResponse.Step(s.getStepName(), s.getAttempt(), s.getStatus(),
                                s.getDurationMs(), s.getErrorCode()))
                        .toList()
                : null;
        return new KycRequestResponse(r.getId(), r.getCustomerId(), r.getKycType(), r.getStatus().name(),
                r.getFailureCode(), r.getFailureReason(), result, steps, r.getCreatedAt(), r.getCompletedAt());
    }

    private KycRequestResponse.Result toResult(KycResult result) {
        Map<String, Object> scores = result.getMatchScoresJson() == null ? null
                : jsonMapper.readValue(result.getMatchScoresJson(), new TypeReference<Map<String, Object>>() { });
        return new KycRequestResponse.Result(result.getDecision(), mask(result.getReferenceNumber()), scores);
    }

    private static String mask(String reference) {
        if (reference == null || reference.length() <= 4) {
            return reference;
        }
        return "X".repeat(reference.length() - 4) + reference.substring(reference.length() - 4);
    }
}
