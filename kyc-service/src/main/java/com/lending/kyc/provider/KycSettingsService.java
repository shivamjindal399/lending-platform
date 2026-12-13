package com.lending.kyc.provider;

import com.lending.common.error.ApiException;
import com.lending.kyc.request.KycErrorCode;
import com.lending.kyc.request.KycTypeConfig;
import com.lending.kyc.request.KycTypeConfigRepository;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
public class KycSettingsService {

    private final KycTypeConfigRepository repository;
    private final JsonMapper jsonMapper;

    public KycSettingsService(KycTypeConfigRepository repository, JsonMapper jsonMapper) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
    }

    /** @throws ApiException KYC_TYPE_NOT_SUPPORTED if the type is unknown or switched off */
    public KycSettings enabledSettings(String kycType) {
        KycTypeConfig config = repository.findById(kycType)
                .filter(KycTypeConfig::isEnabled)
                .orElseThrow(() -> new ApiException(KycErrorCode.KYC_TYPE_NOT_SUPPORTED));
        JsonNode json = jsonMapper.readTree(config.getConfigJson());
        return new KycSettings(
                config.getKycType(),
                config.getProvider(),
                json.path("nameMatchThreshold").asDouble(0.85),
                json.path("maxAttempts").asInt(3),
                json.path("initialBackoffMs").asLong(500));
    }
}
