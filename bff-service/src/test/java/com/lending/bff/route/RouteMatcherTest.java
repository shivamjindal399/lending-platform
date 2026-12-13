package com.lending.bff.route;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RouteMatcherTest {

    private final RouteMatcher matcher = new RouteMatcher();
    private final RouteTable table = new RouteTable(List.of(
            route(1, "GET", "/v1/customers/me"),
            route(2, "PATCH", "/v1/customers/me"),
            route(3, "POST", "/v1/kyc/{type}/initiate")), Map.of());

    @Test
    void matchesExactPathAndMethod() {
        assertThat(matcher.match(table, "PATCH", "/v1/customers/me")).get()
                .extracting(m -> m.route().id()).isEqualTo(2L);
    }

    @Test
    void capturesTemplateVariables() {
        RouteMatcher.Match match = matcher.match(table, "POST", "/v1/kyc/ckyc/initiate").orElseThrow();

        assertThat(match.route().id()).isEqualTo(3L);
        assertThat(match.pathVariables()).containsEntry("type", "ckyc");
    }

    @Test
    void wrongMethodOrUnknownPathDoesNotMatch() {
        assertThat(matcher.match(table, "DELETE", "/v1/customers/me")).isEmpty();
        assertThat(matcher.match(table, "GET", "/v1/customers/me/extra")).isEmpty();
    }

    private static Route route(long id, String method, String path) {
        return new Route(id, method, path, "svc", method, "/internal/x", null, true, null, List.of());
    }
}
