package com.lending.bff.rules;

import com.lending.bff.gateway.BffErrorCode;
import com.lending.bff.gateway.GatewayContext;
import com.lending.common.error.ApiException;
import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * CUSTOMER_STATUS {"allowed": ["REGISTERED", "KYC_REJECTED"]}
 * Lets the request through only in the listed states. Needs RESOLVE_CUSTOMER before it.
 */
@Component
public class CustomerStatusRule implements GatewayRule {

    @Override
    public String type() {
        return "CUSTOMER_STATUS";
    }

    @Override
    public void before(GatewayContext ctx, JsonNode params) {
        if (ctx.customerId() == null) {
            throw new ApiException(BffErrorCode.CUSTOMER_NOT_REGISTERED);
        }
        Set<String> allowed = new HashSet<>();
        params.path("allowed").forEach(status -> allowed.add(status.asString()));
        if (!allowed.contains(ctx.customerStatus())) {
            throw new ApiException(BffErrorCode.INVALID_CUSTOMER_STATE,
                    "Not allowed while customer status is " + ctx.customerStatus());
        }
    }
}
