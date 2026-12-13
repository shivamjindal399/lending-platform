package com.lending.auth.sms;

/** Port to an SMS gateway. The only implementation today calls the mock gateway over HTTP. */
public interface SmsSender {

    /** @throws SmsSendException if the gateway did not accept the message */
    void send(String mobile, String message);
}
