package com.lending.bff.admin;

import com.lending.bff.route.Route;
import com.lending.bff.route.RouteCatalog;
import com.lending.bff.route.RouteRepository;
import com.lending.bff.route.RouteRule;
import com.lending.bff.rules.RuleEngine;
import com.lending.common.api.ApiResponse;
import com.lending.common.error.ApiException;
import com.lending.common.error.CommonErrorCode;
import jakarta.validation.Valid;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Manage public routes at runtime (internal, service-token protected).
 * A change is live as soon as the route cache is refreshed: no BFF redeploy.
 */
@RestController
@RequestMapping("/internal/admin/routes")
public class RouteAdminController {

    private final RouteRepository repository;
    private final RouteCatalog catalog;
    private final RuleEngine ruleEngine;
    private final Clock clock;

    public RouteAdminController(RouteRepository repository, RouteCatalog catalog, RuleEngine ruleEngine, Clock clock) {
        this.repository = repository;
        this.catalog = catalog;
        this.ruleEngine = ruleEngine;
        this.clock = clock;
    }

    @GetMapping
    public ApiResponse<List<Route>> list() {
        return ApiResponse.ok(repository.routes(false));
    }

    /** Adds a route. It is stored and live at once (the cache is refreshed). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Map<String, Object>> create(@Valid @RequestBody RouteRequest request) {
        if (!repository.services().containsKey(request.serviceName())) {
            throw new ApiException(CommonErrorCode.VALIDATION_FAILED, "Unknown service " + request.serviceName());
        }
        List<RouteRule> rules = new ArrayList<>();
        for (int i = 0; i < request.rules().size(); i++) {
            RouteRequest.Rule rule = request.rules().get(i);
            if (!ruleEngine.supports(rule.type())) {
                throw new ApiException(CommonErrorCode.VALIDATION_FAILED, "Unknown rule type " + rule.type());
            }
            rules.add(new RouteRule(rule.type(), i + 1, rule.params() == null ? "{}" : rule.params().toString()));
        }
        long id = repository.insert(new Route(0, request.httpMethod(), request.publicPath(), request.serviceName(),
                request.downstreamMethod(), request.downstreamPath(), request.timeoutMs(), true,
                request.description(), rules), clock.instant());
        catalog.refresh();
        return ApiResponse.ok(Map.of("id", id, "publicPath", request.publicPath()));
    }

    public record EnabledRequest(boolean enabled) {
    }

    /** Switch a route on or off. */
    @PatchMapping("/{id}")
    public ApiResponse<Map<String, Object>> setEnabled(@PathVariable long id, @RequestBody EnabledRequest request) {
        if (!repository.setEnabled(id, request.enabled(), clock.instant())) {
            throw new ApiException(CommonErrorCode.NOT_FOUND, "Route not found");
        }
        catalog.refresh();
        return ApiResponse.ok(Map.of("id", id, "enabled", request.enabled()));
    }

    /** Drop the cached routing table (e.g. after editing api_routes with SQL). */
    @PostMapping("/refresh")
    public ApiResponse<Map<String, Object>> refresh() {
        catalog.refresh();
        return ApiResponse.ok(Map.of("refreshed", true));
    }
}
