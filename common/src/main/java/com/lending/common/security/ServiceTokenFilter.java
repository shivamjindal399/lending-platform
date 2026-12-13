package com.lending.common.security;

import com.lending.common.api.ApiResponse;
import com.lending.common.error.CommonErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Protects every /internal/** endpoint.
 * 1. Authentication: "Authorization: Bearer &lt;service JWT&gt;" must be valid (401 otherwise).
 * 2. Authorisation: the caller must be allowed to use this method + path (403 otherwise).
 * The caller name is stored as a request attribute for per-caller decisions
 * (e.g. only kyc-service may read an unmasked PAN).
 */
public class ServiceTokenFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ServiceTokenFilter.class);

    public static final String CALLER_ATTRIBUTE = "callerService";
    private static final String INTERNAL_PREFIX = "/internal/";
    private static final String BEARER = "Bearer ";

    private final ServiceTokenVerifier verifier;
    private final CallerAccessPolicy accessPolicy;
    private final JsonMapper jsonMapper;

    public ServiceTokenFilter(ServiceTokenVerifier verifier, CallerAccessPolicy accessPolicy, JsonMapper jsonMapper) {
        this.verifier = verifier;
        this.accessPolicy = accessPolicy;
        this.jsonMapper = jsonMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(INTERNAL_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<String> caller = bearerToken(request).flatMap(verifier::verify);
        if (caller.isEmpty()) {
            log.warn("Internal call {} {} rejected: missing or invalid service token", request.getMethod(),
                    request.getRequestURI());
            reject(response, CommonErrorCode.SERVICE_UNAUTHORIZED);
            return;
        }
        if (!accessPolicy.isAllowed(caller.get(), request.getMethod(), request.getRequestURI())) {
            log.warn("Internal call {} {} by {} rejected: not on the allow-list", request.getMethod(),
                    request.getRequestURI(), caller.get());
            reject(response, CommonErrorCode.SERVICE_FORBIDDEN);
            return;
        }
        request.setAttribute(CALLER_ATTRIBUTE, caller.get());
        chain.doFilter(request, response);
    }

    private Optional<String> bearerToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER)) {
            return Optional.empty();
        }
        return Optional.of(header.substring(BEARER.length()).trim());
    }

    private void reject(HttpServletResponse response, CommonErrorCode code) throws IOException {
        response.setStatus(code.httpStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        jsonMapper.writeValue(response.getOutputStream(), ApiResponse.fail(code.name(), code.defaultMessage()));
    }
}
