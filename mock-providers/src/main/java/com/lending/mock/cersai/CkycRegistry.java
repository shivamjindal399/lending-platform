package com.lending.mock.cersai;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Loads ckyc-records.json once and keeps per-PAN call counters for the FLAKY behaviour. */
@Component
public class CkycRegistry {

    /** FLAKY PANs fail this many times in a row, then succeed once, then the cycle repeats. */
    static final int FLAKY_FAILURES = 2;

    private final Map<String, CkycRecord> recordsByPan;
    private final Map<String, AtomicInteger> callsByPan = new ConcurrentHashMap<>();

    public CkycRegistry(JsonMapper jsonMapper) throws IOException {
        try (InputStream in = new ClassPathResource("ckyc-records.json").getInputStream()) {
            this.recordsByPan = jsonMapper.readValue(in, Data.class).records();
        }
    }

    record Data(Map<String, CkycRecord> records) {
    }

    /** Unknown PANs behave as NOT_FOUND. */
    public Optional<CkycRecord> find(String pan) {
        return Optional.ofNullable(pan == null ? null : recordsByPan.get(pan.toUpperCase()));
    }

    public Optional<CkycRecord> findByCkycNumber(String ckycNumber) {
        return recordsByPan.values().stream()
                .filter(r -> r.ckycNumber() != null && r.ckycNumber().equals(ckycNumber))
                .findFirst();
    }

    /** @return true if this call to a FLAKY record should fail */
    public boolean flakyShouldFail(String key) {
        int call = callsByPan.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
        return call % (FLAKY_FAILURES + 1) != 0;
    }
}
