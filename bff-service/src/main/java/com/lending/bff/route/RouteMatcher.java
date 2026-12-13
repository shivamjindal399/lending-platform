package com.lending.bff.route;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/** Finds the route for a method + path. Templates like /v1/kyc/{type}/initiate capture variables. */
@Component
public class RouteMatcher {

    public record Match(Route route, Map<String, String> pathVariables) {
    }

    private final Map<String, PathPattern> patterns = new ConcurrentHashMap<>();

    public Optional<Match> match(RouteTable table, String method, String path) {
        PathContainer container = PathContainer.parsePath(path);
        for (Route route : table.routes()) {
            if (!route.httpMethod().equalsIgnoreCase(method)) {
                continue;
            }
            PathPattern.PathMatchInfo info = pattern(route.publicPath()).matchAndExtract(container);
            if (info != null) {
                return Optional.of(new Match(route, info.getUriVariables()));
            }
        }
        return Optional.empty();
    }

    private PathPattern pattern(String template) {
        return patterns.computeIfAbsent(template, PathPatternParser.defaultInstance::parse);
    }
}
