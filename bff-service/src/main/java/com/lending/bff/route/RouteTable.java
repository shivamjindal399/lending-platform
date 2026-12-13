package com.lending.bff.route;

import java.util.List;
import java.util.Map;

/** Snapshot of the routing configuration: what is cached in Redis under bff:routes. */
public record RouteTable(List<Route> routes, Map<String, DownstreamService> services) {
}
