package com.lending.bff.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import tools.jackson.databind.JsonNode;

/** Body of POST /internal/admin/routes. */
public record RouteRequest(
        @NotBlank @Pattern(regexp = "GET|POST|PUT|PATCH|DELETE") String httpMethod,
        @NotBlank @Pattern(regexp = "/v1/[A-Za-z0-9/_{}-]+", message = "must start with /v1/") String publicPath,
        @NotBlank String serviceName,
        @NotBlank @Pattern(regexp = "GET|POST|PUT|PATCH|DELETE") String downstreamMethod,
        @NotBlank @Pattern(regexp = "/internal/.+", message = "must start with /internal/") String downstreamPath,
        @Min(100) @Max(30000) Integer timeoutMs,
        String description,
        @NotNull List<@Valid Rule> rules) {

    public record Rule(@NotBlank String type, JsonNode params) {
    }
}
