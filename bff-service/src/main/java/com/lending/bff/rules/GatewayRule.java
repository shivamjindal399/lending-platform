package com.lending.bff.rules;

import com.lending.bff.gateway.GatewayContext;
import tools.jackson.databind.JsonNode;

/**
 * A check or enrichment a route can switch on through route_rules.
 * Spring collects all implementations; the rule_type column picks one by type().
 * A new rule = a new class + rows in route_rules, no change elsewhere.
 */
public interface GatewayRule {

    /** Value of route_rules.rule_type, e.g. AUTH_REQUIRED. */
    String type();

    /** Runs before the call is forwarded. Throw ApiException to stop the request. */
    void before(GatewayContext ctx, JsonNode params);

    /** Runs after the downstream answered (e.g. to invalidate a cache). */
    default void after(GatewayContext ctx, JsonNode params, int downstreamStatus) {
    }
}
