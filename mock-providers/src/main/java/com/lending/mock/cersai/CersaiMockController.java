package com.lending.mock.cersai;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Mock of the CKYC (CERSAI) registry. Responses use the registry's own plain JSON shape,
 * not our envelope, because it stands in for an external system.
 *
 * Outcomes are driven by PAN (see ckyc-records.json):
 *   FOUND -> search returns a 14-digit CKYC number, download returns the record
 *   NOT_FOUND -> {"found": false}
 *   TIMEOUT -> sleeps longer than the caller's read timeout
 *   ERROR -> HTTP 500 every time
 *   FLAKY -> HTTP 503 twice, then success (shows retries with backoff)
 */
@RestController
@RequestMapping("/mock/cersai")
public class CersaiMockController {

    private static final Logger log = LoggerFactory.getLogger(CersaiMockController.class);

    private final CkycRegistry registry;
    private final Duration latency;
    private final Duration timeoutDelay;

    public CersaiMockController(CkycRegistry registry,
                                @Value("${mock.cersai.latency:300ms}") Duration latency,
                                @Value("${mock.cersai.timeout-delay:15s}") Duration timeoutDelay) {
        this.registry = registry;
        this.latency = latency;
        this.timeoutDelay = timeoutDelay;
    }

    public record SearchRequest(String pan, String dob) {
    }

    public record DownloadRequest(String ckycNumber) {
    }

    @PostMapping("/search")
    public ResponseEntity<?> search(@RequestBody SearchRequest request) throws InterruptedException {
        Optional<CkycRecord> record = registry.find(request.pan());
        String behaviour = record.map(CkycRecord::behaviour).orElse("NOT_FOUND");
        log.info("CKYC search, behaviour={}", behaviour);

        Optional<ResponseEntity<?>> failure = simulateFailure(behaviour, "search:" + request.pan());
        if (failure.isPresent()) {
            return failure.get();
        }
        Thread.sleep(latency);
        if (!"FOUND".equals(behaviour) && !"FLAKY".equals(behaviour)) {
            return ResponseEntity.ok(Map.of("found", false));
        }
        return ResponseEntity.ok(Map.of("found", true, "ckycNumber", record.get().ckycNumber()));
    }

    @PostMapping("/download")
    public ResponseEntity<?> download(@RequestBody DownloadRequest request) throws InterruptedException {
        Optional<CkycRecord> record = registry.findByCkycNumber(request.ckycNumber());
        if (record.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "CKYC_NUMBER_NOT_FOUND"));
        }
        Optional<ResponseEntity<?>> failure =
                simulateFailure(record.get().behaviour(), "download:" + request.ckycNumber());
        if (failure.isPresent()) {
            return failure.get();
        }
        Thread.sleep(latency);
        CkycRecord r = record.get();
        return ResponseEntity.ok(Map.of(
                "ckycNumber", r.ckycNumber(),
                "fullName", r.fullName(),
                "dob", r.dob(),
                "gender", r.gender(),
                "photoRef", r.photoRef(),
                "addresses", r.addresses()));
    }

    private Optional<ResponseEntity<?>> simulateFailure(String behaviour, String counterKey)
            throws InterruptedException {
        switch (behaviour) {
            case "TIMEOUT" -> {
                Thread.sleep(timeoutDelay);
                return Optional.of(ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT).body(Map.of("error", "TIMEOUT")));
            }
            case "ERROR" -> {
                return Optional.of(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body(Map.of("error", "REGISTRY_INTERNAL_ERROR")));
            }
            case "FLAKY" -> {
                if (registry.flakyShouldFail(counterKey)) {
                    return Optional.of(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                            .body(Map.of("error", "REGISTRY_BUSY")));
                }
                return Optional.empty();
            }
            default -> {
                return Optional.empty();
            }
        }
    }
}
