package com.lending.bff.gateway;

import com.lending.bff.route.DownstreamService;
import com.lending.bff.route.RouteCatalog;
import com.lending.common.security.ServiceTokenIssuer;
import com.lending.common.web.Headers;
import com.lending.common.web.RequestIds;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * The single way the BFF calls an internal service. Every call:
 * - has a timeout (per route or the service default),
 * - carries X-Request-Id and a fresh service token whose audience is the target service.
 */
@Component
public class DownstreamClient {

    private final HttpClient httpClient;
    private final RouteCatalog catalog;
    private final ServiceTokenIssuer tokenIssuer;

    public DownstreamClient(HttpClient httpClient, RouteCatalog catalog, ServiceTokenIssuer tokenIssuer) {
        this.httpClient = httpClient;
        this.catalog = catalog;
        this.tokenIssuer = tokenIssuer;
    }

    public DownstreamService service(String name) {
        DownstreamService service = catalog.table().services().get(name);
        if (service == null) {
            throw new IllegalStateException("Unknown downstream service " + name);
        }
        return service;
    }

    public DownstreamResponse call(String serviceName, String method, String pathAndQuery,
                                   Map<String, String> headers, byte[] body, Duration timeout) {
        DownstreamService service = service(serviceName);
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(service.baseUrl() + pathAndQuery))
                .timeout(timeout != null ? timeout : Duration.ofMillis(service.defaultTimeoutMs()))
                .method(method, body == null || body.length == 0
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofByteArray(body))
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + tokenIssuer.issue(service.name()));
        String requestId = RequestIds.current();
        if (requestId != null) {
            request.header(Headers.REQUEST_ID, requestId);
        }
        headers.forEach(request::header);
        try {
            HttpResponse<byte[]> response = httpClient.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
            return new DownstreamResponse(response.statusCode(), response.body(),
                    response.headers().firstValue("Content-Type").orElse("application/json"));
        } catch (HttpTimeoutException e) {
            throw new DownstreamException(serviceName + " did not answer in time", true);
        } catch (IOException e) {
            throw new DownstreamException(serviceName + " is unreachable: " + e.getMessage(), false);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DownstreamException("Interrupted while calling " + serviceName, false);
        }
    }
}
