package com.lending.bff.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lending.bff.gateway.GatewayContext;
import com.lending.bff.route.Route;
import com.lending.bff.route.RouteRule;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class RuleEngineTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private final List<String> calls = new ArrayList<>();

    @Test
    void runsRulesInOrderWithTheirParams() {
        RuleEngine engine = new RuleEngine(List.of(recording("A"), recording("B")), json);

        engine.before(ctx(new RouteRule("B", 1, "{\"n\":1}"), new RouteRule("A", 2, "{\"n\":2}")));

        assertThat(calls).containsExactly("B:1", "A:2");
    }

    @Test
    void unknownRuleTypeFailsClosed() {
        RuleEngine engine = new RuleEngine(List.of(recording("A")), json);

        assertThatThrownBy(() -> engine.before(ctx(new RouteRule("NOPE", 1, "{}"))))
                .isInstanceOf(IllegalStateException.class);
    }

    private GatewayRule recording(String type) {
        return new GatewayRule() {
            @Override public String type() { return type; }
            @Override public void before(GatewayContext ctx, JsonNode params) {
                calls.add(type + ":" + params.path("n").asInt());
            }
        };
    }

    private GatewayContext ctx(RouteRule... rules) {
        Route route = new Route(1, "GET", "/v1/x", "svc", "GET", "/internal/x", null, true, null, List.of(rules));
        return new GatewayContext(route, Map.of(), "127.0.0.1", null, new byte[0], json);
    }
}
