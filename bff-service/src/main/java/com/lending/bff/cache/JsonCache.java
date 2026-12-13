package com.lending.bff.cache;

import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Small Redis cache of JSON values. It is "fail-soft": if Redis is down, reads are misses and
 * writes are skipped, so the BFF falls back to the source of truth instead of failing requests.
 */
@Component
public class JsonCache {

    private static final Logger log = LoggerFactory.getLogger(JsonCache.class);

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    public JsonCache(StringRedisTemplate redis, JsonMapper jsonMapper) {
        this.redis = redis;
        this.jsonMapper = jsonMapper;
    }

    public <T> Optional<T> get(String key, Class<T> type) {
        try {
            String json = redis.opsForValue().get(key);
            return json == null ? Optional.empty() : Optional.of(jsonMapper.readValue(json, type));
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, cache miss for {}: {}", key, e.getMessage());
            return Optional.empty();
        }
    }

    public void put(String key, Object value, Duration ttl) {
        try {
            redis.opsForValue().set(key, jsonMapper.writeValueAsString(value), ttl);
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, not caching {}: {}", key, e.getMessage());
        }
    }

    public void evict(String key) {
        try {
            redis.delete(key);
        } catch (DataAccessException e) {
            log.warn("Redis unavailable, could not evict {}: {}", key, e.getMessage());
        }
    }
}
