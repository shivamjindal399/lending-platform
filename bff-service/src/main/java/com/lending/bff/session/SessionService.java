package com.lending.bff.session;

import com.lending.bff.cache.CacheKeys;
import com.lending.bff.cache.JsonCache;
import com.lending.bff.config.BffProperties;
import com.lending.bff.gateway.DownstreamClient;
import com.lending.bff.gateway.DownstreamException;
import com.lending.bff.gateway.DownstreamResponse;
import com.lending.common.error.ApiException;
import com.lending.common.error.CommonErrorCode;
import java.util.Map;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Is this session still active? The JWT alone cannot say (logout happens before it expires).
 * Redis cache first (60 s); on a miss ask Auth (MySQL is the source of truth).
 * Logout through the BFF evicts the entry at once, so logout is immediate here.
 * If Auth cannot be reached and nothing is cached, the request is refused (fail closed).
 */
@Service
public class SessionService {

    private final JsonCache cache;
    private final DownstreamClient downstream;
    private final JsonMapper jsonMapper;
    private final BffProperties properties;

    public SessionService(JsonCache cache, DownstreamClient downstream, JsonMapper jsonMapper,
                          BffProperties properties) {
        this.cache = cache;
        this.downstream = downstream;
        this.jsonMapper = jsonMapper;
        this.properties = properties;
    }

    public SessionState state(String sessionId, String accessToken) {
        String key = CacheKeys.session(sessionId);
        return cache.get(key, SessionState.class).orElseGet(() -> {
            SessionState state = introspect(accessToken);
            cache.put(key, state, properties.cache().session());
            return state;
        });
    }

    public void forget(String sessionId) {
        cache.evict(CacheKeys.session(sessionId));
    }

    private SessionState introspect(String accessToken) {
        DownstreamResponse response;
        try {
            response = downstream.call("auth-service", "POST", "/internal/auth/introspect",
                    Map.of("Content-Type", "application/json"),
                    jsonMapper.writeValueAsBytes(Map.of("token", accessToken)), properties.auth().timeout());
        } catch (DownstreamException e) {
            throw new ApiException(e.isTimedOut() ? CommonErrorCode.DOWNSTREAM_TIMEOUT : CommonErrorCode.DOWNSTREAM_ERROR,
                    "Could not verify the session right now");
        }
        if (!response.isSuccess()) {
            throw new ApiException(CommonErrorCode.DOWNSTREAM_ERROR, "Could not verify the session right now");
        }
        JsonNode data = jsonMapper.readTree(response.body()).path("data");
        return new SessionState(data.path("active").asBoolean(false), data.path("userId").asString(null),
                data.path("mobile").asString(null));
    }
}
