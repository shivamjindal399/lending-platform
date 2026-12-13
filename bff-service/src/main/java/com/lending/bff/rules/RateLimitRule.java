package com.lending.bff.rules;

import com.lending.bff.cache.CacheKeys;
import com.lending.bff.gateway.BffErrorCode;
import com.lending.bff.gateway.GatewayContext;
import com.lending.common.error.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * RATE_LIMIT {"keySource": "body.mobile" | "ip" | "user", "limit": 3, "windowSeconds": 600}
 *
 * Fixed window in Redis: INCR the counter, set its expiry on the first hit, reject above the limit.
 * Simple and good enough for abuse protection; a sliding window would smooth the window edges.
 * If Redis is down the request is allowed (fail-open) and a warning is logged: Auth still
 * enforces its own OTP resend cooldown, so this is a trade-off of availability over strictness.
 */
@Component
public class RateLimitRule implements GatewayRule {

    private static final Logger log = LoggerFactory.getLogger(RateLimitRule.class);

    private final StringRedisTemplate redis;

    public RateLimitRule(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public String type() {
        return "RATE_LIMIT";
    }

    @Override
    public void before(GatewayContext ctx, JsonNode params) {
        String keySource = params.path("keySource").asString("ip");
        String keyValue = keyValue(ctx, keySource);
        if (keyValue == null || keyValue.isBlank()) {
            return; // nothing to count on (e.g. body without mobile): downstream validation will reject it
        }
        long limit = params.path("limit").asLong(10);
        Duration window = Duration.ofSeconds(params.path("windowSeconds").asLong(60));
        String key = CacheKeys.rateLimit(ctx.route().id(), keySource, sha256(keyValue));
        try {
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1) {
                redis.expire(key, window);
            }
            if (count != null && count > limit) {
                throw new ApiException(BffErrorCode.RATE_LIMITED);
            }
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, rate limit not enforced: {}", e.getMessage());
        }
    }

    static String keyValue(GatewayContext ctx, String keySource) {
        return switch (keySource) {
            case "ip" -> ctx.clientIp();
            case "user" -> ctx.userId();
            default -> keySource.startsWith("body.")
                    ? ctx.bodyJson().path(keySource.substring("body.".length())).asString(null)
                    : null;
        };
    }

    private static String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
