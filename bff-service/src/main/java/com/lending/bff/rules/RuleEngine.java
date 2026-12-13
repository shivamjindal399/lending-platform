package com.lending.bff.rules;

import com.lending.bff.gateway.GatewayContext;
import com.lending.bff.route.RouteRule;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Applies a route's rules in rule_order. The first rule that throws stops the request. */
@Component
public class RuleEngine {

    private final Map<String, GatewayRule> rulesByType;
    private final JsonMapper jsonMapper;

    public RuleEngine(List<GatewayRule> rules, JsonMapper jsonMapper) {
        this.rulesByType = rules.stream().collect(Collectors.toUnmodifiableMap(GatewayRule::type, Function.identity()));
        this.jsonMapper = jsonMapper;
    }

    public boolean supports(String type) {
        return rulesByType.containsKey(type);
    }

    public void before(GatewayContext ctx) {
        for (RouteRule rule : ctx.route().rules()) {
            rule(rule).before(ctx, params(rule));
        }
    }

    public void after(GatewayContext ctx, int downstreamStatus) {
        for (RouteRule rule : ctx.route().rules()) {
            rule(rule).after(ctx, params(rule), downstreamStatus);
        }
    }

    private GatewayRule rule(RouteRule rule) {
        GatewayRule implementation = rulesByType.get(rule.type());
        if (implementation == null) {
            // A route that names an unknown rule is a configuration bug: fail closed, never skip a check.
            throw new IllegalStateException("Unknown rule type " + rule.type() + " on route " + rule);
        }
        return implementation;
    }

    private JsonNode params(RouteRule rule) {
        return rule.params() == null ? jsonMapper.createObjectNode() : jsonMapper.readTree(rule.params());
    }
}
