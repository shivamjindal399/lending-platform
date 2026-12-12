package com.lending.common.security;

import com.lending.common.api.ApiResponse;
import com.lending.common.error.CommonErrorCode;
import com.lending.common.web.Headers;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Protects every /internal/** endpoint: the caller must send a known X-Service-Token.
 * The matched caller name (e.g. "kyc-service") is stored as a request attribute so a service
 * can make per-caller decisions, e.g. only kyc-service may read unmasked PAN.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ServiceTokenFilter extends OncePerRequestFilter {

    public static final String CALLER_ATTRIBUTE = "callerService";
    private static final String INTERNAL_PREFIX = "/internal/";

    private final InternalAuthProperties properties;
    private final JsonMapper jsonMapper;

    public ServiceTokenFilter(InternalAuthProperties properties, JsonMapper jsonMapper) {
        this.properties = properties;
        this.jsonMapper = jsonMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(INTERNAL_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<String> caller = findCaller(request.getHeader(Headers.SERVICE_TOKEN));
        if (caller.isEmpty()) {
            CommonErrorCode code = CommonErrorCode.SERVICE_UNAUTHORIZED;
            response.setStatus(code.httpStatus().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            jsonMapper.writeValue(response.getOutputStream(), ApiResponse.fail(code.name(), code.defaultMessage()));
            return;
        }
        request.setAttribute(CALLER_ATTRIBUTE, caller.get());
        chain.doFilter(request, response);
    }

    private Optional<String> findCaller(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        byte[] given = token.getBytes(StandardCharsets.UTF_8);
        for (Map.Entry<String, String> entry : properties.callers().entrySet()) {
            // Constant-time comparison so response timing does not leak the token.
            if (MessageDigest.isEqual(given, entry.getValue().getBytes(StandardCharsets.UTF_8))) {
                return Optional.of(entry.getKey());
            }
        }
        return Optional.empty();
    }
}
