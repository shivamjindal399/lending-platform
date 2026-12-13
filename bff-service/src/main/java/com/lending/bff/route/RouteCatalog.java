package com.lending.bff.route;

import com.lending.bff.cache.CacheKeys;
import com.lending.bff.cache.JsonCache;
import com.lending.bff.config.BffProperties;
import org.springframework.stereotype.Component;

/**
 * The routing table: Redis first (shared by all BFF instances), MySQL on a miss.
 * Admin changes call refresh(), which evicts the cache, so every instance picks up the
 * new routes on its next request; without a refresh they appear within the TTL (5 min).
 */
@Component
public class RouteCatalog {

    private final RouteRepository repository;
    private final JsonCache cache;
    private final BffProperties properties;

    public RouteCatalog(RouteRepository repository, JsonCache cache, BffProperties properties) {
        this.repository = repository;
        this.cache = cache;
        this.properties = properties;
    }

    public RouteTable table() {
        return cache.get(CacheKeys.ROUTES, RouteTable.class).orElseGet(() -> {
            RouteTable table = new RouteTable(repository.routes(true), repository.services());
            cache.put(CacheKeys.ROUTES, table, properties.cache().routes());
            return table;
        });
    }

    public void refresh() {
        cache.evict(CacheKeys.ROUTES);
    }
}
