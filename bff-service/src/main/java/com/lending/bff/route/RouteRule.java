package com.lending.bff.route;

/** One configured rule of a route (a row of route_rules). params is the raw JSON. */
public record RouteRule(String type, int order, String params) {
}
