package com.lending.kyc.flow.ckyc;

import com.lending.kyc.provider.ProviderCallAuditor;
import com.lending.kyc.provider.ProviderException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * HTTP client for the CKYC (CERSAI) registry. Every exchange is written to the audit table,
 * encrypted, whatever the outcome. Failures are classified so the caller knows whether to retry.
 */
@Component
public class CersaiClient {

    static final String PROVIDER = "CERSAI";

    private final RestClient restClient;
    private final ProviderCallAuditor auditor;
    private final JsonMapper jsonMapper;

    public CersaiClient(@Qualifier("cersaiRestClient") RestClient restClient, ProviderCallAuditor auditor,
                        JsonMapper jsonMapper) {
        this.restClient = restClient;
        this.auditor = auditor;
        this.jsonMapper = jsonMapper;
    }

    public record SearchResult(boolean found, String ckycNumber) {
    }

    public record CkycAddress(String type, String line1, String line2, String city, String state, String pincode) {
    }

    public record CkycRecord(String ckycNumber, String fullName, LocalDate dob, String gender, String photoRef,
                             List<CkycAddress> addresses) {

        @Override
        public String toString() {
            return "CkycRecord[ckycNumber=****]";
        }
    }

    public SearchResult search(String requestId, String pan, LocalDate dob) {
        return post(requestId, "SEARCH", "/mock/cersai/search",
                Map.of("pan", pan, "dob", dob.toString()), SearchResult.class);
    }

    public CkycRecord download(String requestId, String ckycNumber) {
        return post(requestId, "DOWNLOAD", "/mock/cersai/download", Map.of("ckycNumber", ckycNumber), CkycRecord.class);
    }

    private <T> T post(String requestId, String operation, String path, Map<String, String> body, Class<T> type) {
        String requestJson = jsonMapper.writeValueAsString(body);
        long start = System.nanoTime();
        RawResponse response;
        try {
            response = restClient.post().uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestJson)
                    .exchange((req, res) -> new RawResponse(res.getStatusCode().value(),
                            new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8)));
        } catch (ResourceAccessException e) {
            auditor.record(requestId, PROVIDER, operation, requestJson, null, null, "TIMEOUT", elapsedMs(start));
            throw new ProviderException("REGISTRY_TIMEOUT", "CKYC registry did not answer in time", true);
        }
        long latency = elapsedMs(start);
        if (response.status() >= 500) {
            auditor.record(requestId, PROVIDER, operation, requestJson, response.body(), response.status(),
                    "SERVER_ERROR", latency);
            throw new ProviderException("REGISTRY_ERROR", "CKYC registry returned HTTP " + response.status(), true);
        }
        if (response.status() >= 400) {
            auditor.record(requestId, PROVIDER, operation, requestJson, response.body(), response.status(),
                    "CLIENT_ERROR", latency);
            throw new ProviderException("REGISTRY_REJECTED_REQUEST",
                    "CKYC registry returned HTTP " + response.status(), false);
        }
        auditor.record(requestId, PROVIDER, operation, requestJson, response.body(), response.status(), "SUCCESS", latency);
        return jsonMapper.readValue(response.body(), type);
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private record RawResponse(int status, String body) {
    }
}
