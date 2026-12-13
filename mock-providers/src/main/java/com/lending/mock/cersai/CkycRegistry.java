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

    /**
     * Exact PAN first; otherwise a PAN of the same "family" (same 5 letters and last letter, any 4 digits),
     * so ABCDE0001F, ABCDE0002F... all behave like ABCDE1234F. PAN is unique per customer, so this lets the
     * Postman collections register a fresh customer on every run. Unknown PANs behave as NOT_FOUND.
     */
    public Optional<CkycRecord> find(String pan) {
        if (pan == null || pan.length() != 10) {
            return Optional.empty();
        }
        String upper = pan.toUpperCase();
        CkycRecord exact = recordsByPan.get(upper);
        if (exact != null) {
            return Optional.of(exact);
        }
        return recordsByPan.entrySet().stream()
                .filter(e -> family(e.getKey()).equals(family(upper)))
                .map(Map.Entry::getValue)
                .findFirst();
    }

    private static String family(String pan) {
        return pan.substring(0, 5) + pan.charAt(9);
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
