package com.lending.common.web;

/** Header names used between the BFF and internal services. */
public final class Headers {

    public static final String REQUEST_ID = "X-Request-Id";
    public static final String SERVICE_TOKEN = "X-Service-Token";
    public static final String USER_ID = "X-User-Id";
    public static final String CUSTOMER_ID = "X-Customer-Id";
    public static final String SESSION_ID = "X-Session-Id";
    public static final String USER_MOBILE = "X-User-Mobile";
    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private Headers() {
    }
}
