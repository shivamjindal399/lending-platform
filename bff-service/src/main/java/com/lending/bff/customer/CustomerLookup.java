package com.lending.bff.customer;

import com.lending.bff.cache.CacheKeys;
import com.lending.bff.cache.JsonCache;
import com.lending.bff.config.BffProperties;
import com.lending.bff.gateway.DownstreamClient;
import com.lending.bff.gateway.DownstreamException;
import com.lending.bff.gateway.DownstreamResponse;
import com.lending.common.error.ApiException;
import com.lending.common.error.CommonErrorCode;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * userId -> customer, cached 30 s. "Not registered" is NOT cached, so a user who just
 * registered is recognised on the very next request.
 */
@Service
public class CustomerLookup {

    private final JsonCache cache;
    private final DownstreamClient downstream;
    private final JsonMapper jsonMapper;
    private final BffProperties properties;

    public CustomerLookup(JsonCache cache, DownstreamClient downstream, JsonMapper jsonMapper,
                          BffProperties properties) {
        this.cache = cache;
        this.downstream = downstream;
        this.jsonMapper = jsonMapper;
        this.properties = properties;
    }

    public Optional<CustomerRef> find(String userId) {
        String key = CacheKeys.customer(userId);
        Optional<CustomerRef> cached = cache.get(key, CustomerRef.class);
        if (cached.isPresent()) {
            return cached;
        }
        Optional<CustomerRef> fresh = load(userId);
        fresh.ifPresent(ref -> cache.put(key, ref, properties.cache().customer()));
        return fresh;
    }

    public void forget(String userId) {
        cache.evict(CacheKeys.customer(userId));
    }

    private Optional<CustomerRef> load(String userId) {
        DownstreamResponse response;
        try {
            response = downstream.call("customer-service", "GET", "/internal/customers/by-user/" + userId,
                    Map.of(), null, null);
        } catch (DownstreamException e) {
            throw new ApiException(e.isTimedOut() ? CommonErrorCode.DOWNSTREAM_TIMEOUT : CommonErrorCode.DOWNSTREAM_ERROR,
                    "Could not load customer right now");
        }
        if (response.status() == 404) {
            return Optional.empty();
        }
        if (!response.isSuccess()) {
            throw new ApiException(CommonErrorCode.DOWNSTREAM_ERROR, "Could not load customer right now");
        }
        JsonNode data = jsonMapper.readTree(response.body()).path("data");
        return Optional.of(new CustomerRef(data.path("customerId").asString(), data.path("status").asString()));
    }
}
