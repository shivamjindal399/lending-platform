package com.lending.common.security;

import java.util.List;
import java.util.Map;
import org.springframework.util.AntPathMatcher;

/**
 * Least-privilege allow-list: which internal endpoints each caller may use.
 * Rules look like "GET /internal/customers/*" or "* /internal/**".
 */
public class CallerAccessPolicy {

    private final Map<String, List<String>> allowByCaller;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public CallerAccessPolicy(Map<String, InternalAuthProperties.Caller> callers) {
        this.allowByCaller = callers.entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> e.getValue().allow()));
    }

    public boolean isAllowed(String caller, String method, String path) {
        return allowByCaller.getOrDefault(caller, List.of()).stream()
                .anyMatch(rule -> matches(rule, method, path));
    }

    private boolean matches(String rule, String method, String path) {
        String[] parts = rule.trim().split("\\s+", 2);
        if (parts.length != 2) {
            return false;
        }
        boolean methodOk = "*".equals(parts[0]) || parts[0].equalsIgnoreCase(method);
        return methodOk && pathMatcher.match(parts[1], path);
    }
}
