package com.lending.bff.config;

import java.net.http.HttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BffConfig {

    /**
     * One shared HTTP client for all proxied calls. The read timeout is set per request
     * (from the route), the connect timeout here. Never follows redirects.
     */
    @Bean
    public HttpClient downstreamHttpClient(BffProperties properties) {
        return HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }
}
