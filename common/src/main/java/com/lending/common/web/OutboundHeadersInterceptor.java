package com.lending.common.web;

import com.lending.common.security.ServiceTokenIssuer;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Added to the RestClient a service uses to call ONE other internal service:
 * forwards the correlation id and attaches a fresh service token whose audience is that service.
 */
public class OutboundHeadersInterceptor implements ClientHttpRequestInterceptor {

    private final ServiceTokenIssuer tokenIssuer;
    private final String targetService;

    public OutboundHeadersInterceptor(ServiceTokenIssuer tokenIssuer, String targetService) {
        this.tokenIssuer = tokenIssuer;
        this.targetService = targetService;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        String requestId = RequestIds.current();
        if (requestId != null) {
            request.getHeaders().set(Headers.REQUEST_ID, requestId);
        }
        request.getHeaders().set(HttpHeaders.AUTHORIZATION, "Bearer " + tokenIssuer.issue(targetService));
        return execution.execute(request, body);
    }
}
