package com.lending.auth.sms;

import com.lending.common.pii.PiiMasker;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Calls the (mock) SMS gateway. Deliberately NO retry: sending is not idempotent,
 * so a retry after a timeout could deliver two different OTPs. The user can press "resend".
 */
@Component
public class HttpSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(HttpSmsSender.class);

    private final RestClient restClient;

    public HttpSmsSender(@Qualifier("smsRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public void send(String mobile, String message) {
        try {
            restClient.post()
                    .uri("/mock/sms/send")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("mobile", mobile, "message", message))
                    .retrieve()
                    .toBodilessEntity();
            log.info("SMS sent to {}", PiiMasker.maskMobile(mobile));
        } catch (RestClientException e) {
            log.warn("SMS gateway failed for {}: {}", PiiMasker.maskMobile(mobile), e.getClass().getSimpleName());
            throw new SmsSendException("SMS gateway failed", e);
        }
    }
}
