package com.lending.bff.gateway;

import com.lending.bff.route.RouteCatalog;
import com.lending.bff.route.RouteMatcher;
import com.lending.bff.rules.RuleEngine;
import com.lending.common.error.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

/**
 * The only public controller: every /v1/** request goes through the same pipeline
 *   find route -> run its rules -> forward -> run after-rules -> return the downstream answer.
 * Which APIs exist and which checks they get is data in bff_db, not code here.
 */
@RestController
public class GatewayController {

    private static final int MAX_BODY_BYTES = 64 * 1024;

    private final RouteCatalog catalog;
    private final RouteMatcher matcher;
    private final RuleEngine ruleEngine;
    private final DownstreamProxy proxy;
    private final JsonMapper jsonMapper;

    public GatewayController(RouteCatalog catalog, RouteMatcher matcher, RuleEngine ruleEngine,
                             DownstreamProxy proxy, JsonMapper jsonMapper) {
        this.catalog = catalog;
        this.matcher = matcher;
        this.ruleEngine = ruleEngine;
        this.proxy = proxy;
        this.jsonMapper = jsonMapper;
    }

    @RequestMapping("/v1/**")
    public ResponseEntity<byte[]> handle(HttpServletRequest request) throws IOException {
        RouteMatcher.Match match = matcher.match(catalog.table(), request.getMethod(), request.getRequestURI())
                .orElseThrow(() -> new ApiException(BffErrorCode.ROUTE_NOT_FOUND));

        GatewayContext ctx = new GatewayContext(match.route(), match.pathVariables(), request.getRemoteAddr(),
                bearerToken(request), readBody(request), jsonMapper);

        ruleEngine.before(ctx);
        DownstreamResponse response = proxy.forward(ctx, request.getQueryString(), headers(request));
        ruleEngine.after(ctx, response.status());

        return ResponseEntity.status(response.status())
                .header(HttpHeaders.CONTENT_TYPE, response.contentType())
                .body(response.body());
    }

    private static String bearerToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        return header != null && header.startsWith("Bearer ") ? header.substring(7).trim() : null;
    }

    private static byte[] readBody(HttpServletRequest request) throws IOException {
        try (InputStream in = request.getInputStream()) {
            byte[] body = in.readNBytes(MAX_BODY_BYTES + 1);
            if (body.length > MAX_BODY_BYTES) {
                throw new ApiException(BffErrorCode.REQUEST_TOO_LARGE);
            }
            return body;
        }
    }

    /** Lower-cased header names -> first value. */
    private static Map<String, String> headers(HttpServletRequest request) {
        Map<String, String> headers = new HashMap<>();
        for (String name : Collections.list(request.getHeaderNames())) {
            headers.put(name.toLowerCase(), request.getHeader(name));
        }
        return headers;
    }
}
