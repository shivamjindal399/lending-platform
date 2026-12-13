package com.lending.bff.rules;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lending.bff.gateway.GatewayContext;
import com.lending.bff.route.Route;
import com.lending.common.error.ApiException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class CustomerStatusRuleTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private final CustomerStatusRule rule = new CustomerStatusRule();
    private final JsonNode params = json.readTree("{\"allowed\": [\"REGISTERED\", \"KYC_REJECTED\"]}");

    @Test
    void allowedStatusPasses() {
        GatewayContext ctx = ctx();
        ctx.customer("c1", "KYC_REJECTED");

        assertThatCode(() -> rule.before(ctx, params)).doesNotThrowAnyException();
    }

    @Test
    void otherStatusIsForbidden() {
        GatewayContext ctx = ctx();
        ctx.customer("c1", "KYC_VERIFIED");

        assertThatThrownBy(() -> rule.before(ctx, params)).isInstanceOf(ApiException.class)
                .hasMessageContaining("KYC_VERIFIED");
    }

    @Test
    void noCustomerMeansNotRegistered() {
        assertThatThrownBy(() -> rule.before(ctx(), params))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> org.assertj.core.api.Assertions.assertThat(e.errorCode().name())
                                .isEqualTo("CUSTOMER_NOT_REGISTERED"));
    }

    private GatewayContext ctx() {
        Route route = new Route(1, "POST", "/v1/x", "svc", "POST", "/internal/x", null, true, null, List.of());
        return new GatewayContext(route, Map.of(), "127.0.0.1", null, new byte[0], json);
    }
}
