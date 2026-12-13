package com.lending.bff.rules;

import com.lending.bff.customer.CustomerLookup;
import com.lending.bff.customer.CustomerRef;
import com.lending.bff.gateway.BffErrorCode;
import com.lending.bff.gateway.GatewayContext;
import com.lending.common.error.ApiException;
import java.util.Optional;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * RESOLVE_CUSTOMER {"required": true|false}
 * Finds the customer of the logged-in user (needs AUTH_REQUIRED before it) and puts
 * customerId + status on the context. required=true -> 403 CUSTOMER_NOT_REGISTERED if none.
 * After any successful write the cached customer is dropped, as its status may have changed.
 */
@Component
public class ResolveCustomerRule implements GatewayRule {

    private final CustomerLookup customerLookup;

    public ResolveCustomerRule(CustomerLookup customerLookup) {
        this.customerLookup = customerLookup;
    }

    @Override
    public String type() {
        return "RESOLVE_CUSTOMER";
    }

    @Override
    public void before(GatewayContext ctx, JsonNode params) {
        if (ctx.userId() == null) {
            throw new IllegalStateException("RESOLVE_CUSTOMER needs AUTH_REQUIRED before it");
        }
        Optional<CustomerRef> customer = customerLookup.find(ctx.userId());
        if (customer.isPresent()) {
            ctx.customer(customer.get().customerId(), customer.get().status());
        } else if (params.path("required").asBoolean(true)) {
            throw new ApiException(BffErrorCode.CUSTOMER_NOT_REGISTERED);
        }
    }

    @Override
    public void after(GatewayContext ctx, JsonNode params, int downstreamStatus) {
        boolean write = !"GET".equals(ctx.route().httpMethod());
        if (write && downstreamStatus < 300) {
            customerLookup.forget(ctx.userId());
        }
    }
}
