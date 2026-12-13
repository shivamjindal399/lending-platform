package com.lending.kyc.flow;

import com.lending.common.error.ApiException;
import com.lending.kyc.request.KycErrorCode;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class KycFlowRegistry {

    private final Map<String, KycFlow> flowsByType;

    public KycFlowRegistry(List<KycFlow> flows) {
        this.flowsByType = flows.stream().collect(Collectors.toUnmodifiableMap(KycFlow::type, Function.identity()));
    }

    public KycFlow get(String kycType) {
        KycFlow flow = flowsByType.get(kycType);
        if (flow == null) {
            throw new ApiException(KycErrorCode.KYC_TYPE_NOT_SUPPORTED);
        }
        return flow;
    }
}
