package com.lending.bff.route;

import java.util.List;

/** One public endpoint (a row of api_routes) with its enabled rules in order. */
public record Route(
        long id,
        String httpMethod,
        String publicPath,
        String serviceName,
        String downstreamMethod,
        String downstreamPath,
        Integer timeoutMs,
        boolean enabled,
        String description,
        List<RouteRule> rules) {
}
