package com.lending.bff.gateway;

import com.lending.bff.route.Route;
import com.lending.common.error.ApiException;
import com.lending.common.error.CommonErrorCode;
import com.lending.common.web.Headers;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Forwards a public request to its internal endpoint and shapes the answer.
 *
 * - Identity headers are built from the verified context only (client X-User-* headers are dropped).
 * - Retries: only GET (safe and idempotent), once, after a short pause, on timeout / connection
 *   failure / 502-504. POST/PATCH are never retried here, so nothing is ever applied twice.
 * - Answers: a downstream envelope is passed through as is. Anything else (an HTML error page,
 *   an internal service-auth failure) becomes a generic 502, so internals never leak to clients.
 */
@Component
public class DownstreamProxy {

    private static final Logger log = LoggerFactory.getLogger(DownstreamProxy.class);
    private static final Pattern TEMPLATE_VARIABLE = Pattern.compile("\\{(\\w+)}");
    private static final Duration RETRY_PAUSE = Duration.ofMillis(200);

    private final DownstreamClient client;
    private final JsonMapper jsonMapper;

    public DownstreamProxy(DownstreamClient client, JsonMapper jsonMapper) {
        this.client = client;
        this.jsonMapper = jsonMapper;
    }

    public DownstreamResponse forward(GatewayContext ctx, String clientQuery, Map<String, String> clientHeaders) {
        Route route = ctx.route();
        String path = expand(route.downstreamPath(), ctx.templateValues());
        if (clientQuery != null && !clientQuery.isBlank()) {
            path += (path.contains("?") ? "&" : "?") + clientQuery;
        }
        Map<String, String> headers = headers(ctx, clientHeaders);
        Duration timeout = route.timeoutMs() == null ? null : Duration.ofMillis(route.timeoutMs());
        boolean retryable = "GET".equals(route.downstreamMethod());

        DownstreamResponse response = send(route, path, headers, ctx.body(), timeout, retryable);
        return shape(route, response);
    }

    private DownstreamResponse send(Route route, String path, Map<String, String> headers, byte[] body,
                                    Duration timeout, boolean retryable) {
        int maxAttempts = retryable ? 2 : 1;
        for (int attempt = 1; ; attempt++) {
            try {
                DownstreamResponse response = client.call(route.serviceName(), route.downstreamMethod(), path,
                        headers, body, timeout);
                boolean gatewayError = response.status() >= 502 && response.status() <= 504;
                if (gatewayError && attempt < maxAttempts) {
                    log.info("GET {} answered {}, retrying once", route.publicPath(), response.status());
                    pause();
                    continue;
                }
                return response;
            } catch (DownstreamException e) {
                if (attempt < maxAttempts) {
                    log.info("GET {} failed ({}), retrying once", route.publicPath(), e.getMessage());
                    pause();
                    continue;
                }
                log.warn("{} {} failed: {}", route.httpMethod(), route.publicPath(), e.getMessage());
                throw new ApiException(e.isTimedOut() ? CommonErrorCode.DOWNSTREAM_TIMEOUT
                        : CommonErrorCode.DOWNSTREAM_ERROR);
            }
        }
    }

    private DownstreamResponse shape(Route route, DownstreamResponse response) {
        JsonNode body = envelope(response.body());
        if (body == null) {
            log.warn("{} {}: downstream answered {} without an API envelope", route.httpMethod(), route.publicPath(),
                    response.status());
            throw new ApiException(CommonErrorCode.DOWNSTREAM_ERROR);
        }
        String errorCode = body.path("error").path("code").asString("");
        if (errorCode.startsWith("SERVICE_")) {
            // Our own service-to-service auth failed: a platform problem, not the client's.
            log.error("{} {}: downstream refused the BFF's service token ({})", route.httpMethod(),
                    route.publicPath(), errorCode);
            throw new ApiException(CommonErrorCode.DOWNSTREAM_ERROR);
        }
        return response;
    }

    private JsonNode envelope(byte[] body) {
        try {
            JsonNode node = jsonMapper.readTree(body);
            return node != null && node.has("success") ? node : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Map<String, String> headers(GatewayContext ctx, Map<String, String> clientHeaders) {
        Map<String, String> headers = new HashMap<>();
        // From the client: only harmless, explicitly allowed headers.
        copy(clientHeaders, headers, "Content-Type");
        copy(clientHeaders, headers, Headers.IDEMPOTENCY_KEY);
        // From the verified context: who is calling.
        put(headers, Headers.USER_ID, ctx.userId());
        put(headers, Headers.SESSION_ID, ctx.sessionId());
        put(headers, Headers.USER_MOBILE, ctx.mobile());
        put(headers, Headers.CUSTOMER_ID, ctx.customerId());
        return headers;
    }

    private static void copy(Map<String, String> from, Map<String, String> to, String name) {
        put(to, name, from.get(name.toLowerCase()));
    }

    private static void put(Map<String, String> headers, String name, String value) {
        if (value != null && !value.isBlank()) {
            headers.put(name, value);
        }
    }

    /** /internal/customers/{customerId} + {customerId=abc} -> /internal/customers/abc */
    static String expand(String template, Map<String, String> values) {
        Matcher matcher = TEMPLATE_VARIABLE.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String value = values.get(matcher.group(1));
            if (value == null) {
                throw new IllegalStateException("No value for {" + matcher.group(1) + "} in route " + template);
            }
            matcher.appendReplacement(out,
                    Matcher.quoteReplacement(URLEncoder.encode(value, StandardCharsets.UTF_8)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static void pause() {
        try {
            Thread.sleep(RETRY_PAUSE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
