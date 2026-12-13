package com.lending.auth.api;

import com.lending.auth.api.dto.DevTokenRequest;
import com.lending.auth.config.AuthProperties;
import com.lending.auth.token.AccessToken;
import com.lending.auth.token.AccessTokenService;
import com.lending.common.api.ApiResponse;
import jakarta.validation.Valid;
import java.time.Clock;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * DEV / EVALUATION ONLY (auth.dev-endpoints-enabled=true). Not even created in production.
 * Returns a correctly signed but already expired access token, so the
 * "expired token -> 401" case can be tested without waiting 15 minutes.
 */
@RestController
@ConditionalOnProperty(name = "auth.dev-endpoints-enabled", havingValue = "true")
public class DevTokenController {

    private final AccessTokenService accessTokenService;
    private final AuthProperties properties;
    private final Clock clock;

    public DevTokenController(AccessTokenService accessTokenService, AuthProperties properties, Clock clock) {
        this.accessTokenService = accessTokenService;
        this.properties = properties;
        this.clock = clock;
    }

    @PostMapping("/internal/dev/tokens/expired")
    public ApiResponse<Map<String, String>> expiredToken(@Valid @RequestBody DevTokenRequest body) {
        AccessToken token = accessTokenService.issueAt(body.userId(), body.sessionId(),
                clock.instant().minus(properties.tokens().accessTtl()).minusSeconds(60));
        return ApiResponse.ok(Map.of("accessToken", token.value(), "expiredAt", token.expiresAt().toString()));
    }
}
