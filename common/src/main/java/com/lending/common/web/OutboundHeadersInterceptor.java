package com.lending.common.web;

import java.io.IOException;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Added to every RestClient a service uses for internal calls: forwards the correlation id
 * and attaches this service's own service token.
 */
public class OutboundHeadersInterceptor implements ClientHttpRequestInterceptor {

    private final String serviceToken;

    public OutboundHeadersInterceptor(String serviceToken) {
        this.serviceToken = serviceToken;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        String requestId = RequestIds.current();
        if (requestId != null) {
            request.getHeaders().set(Headers.REQUEST_ID, requestId);
        }
        if (serviceToken != null && !serviceToken.isBlank()) {
            request.getHeaders().set(Headers.SERVICE_TOKEN, serviceToken);
        }
        return execution.execute(request, body);
    }
}
