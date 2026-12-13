package com.lending.bff.route;

public record DownstreamService(String name, String baseUrl, int defaultTimeoutMs) {
}
