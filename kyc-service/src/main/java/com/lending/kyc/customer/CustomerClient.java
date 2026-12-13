package com.lending.kyc.customer;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Internal calls to Customer Service, authenticated with kyc-service's signed service token. */
@Component
public class CustomerClient {

    /** Error codes that may succeed if sent again later. */
    private static final Set<String> RETRYABLE_CODES = Set.of("VERSION_CONFLICT", "DUPLICATE_RESOURCE");

    private final RestClient restClient;
    private final JsonMapper jsonMapper;

    public CustomerClient(@Qualifier("customerRestClient") RestClient restClient, JsonMapper jsonMapper) {
        this.restClient = restClient;
        this.jsonMapper = jsonMapper;
    }

    /** Unmasked name / DOB / PAN, needed to query the registry. */
    public CustomerProfile kycProfile(String customerId) {
        JsonNode data = call(restClient.get().uri("/internal/customers/{id}/kyc-profile", customerId));
        return jsonMapper.treeToValue(data, CustomerProfile.class);
    }

    /** Delivers one status event (the outbox payload, already JSON). */
    public void updateStatus(String customerId, String statusEventJson) {
        call(restClient.put().uri("/internal/customers/{id}/status", customerId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(statusEventJson));
    }

    private JsonNode call(RestClient.RequestHeadersSpec<?> request) {
        Response response;
        try {
            response = request.exchange((req, res) -> new Response(res.getStatusCode().value(),
                    new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8)));
        } catch (ResourceAccessException e) {
            throw new CustomerCallException("Customer Service unreachable or timed out: " + e.getMessage(), true);
        }
        JsonNode body = response.body().isBlank() ? null : jsonMapper.readTree(response.body());
        if (response.status() >= 200 && response.status() < 300) {
            return body == null ? null : body.get("data");
        }
        String code = body == null ? "HTTP_" + response.status() : body.path("error").path("code").asString("UNKNOWN");
        boolean retryable = response.status() >= 500 || RETRYABLE_CODES.contains(code);
        throw new CustomerCallException("Customer Service returned " + response.status() + " " + code, retryable);
    }

    private record Response(int status, String body) {
    }
}
