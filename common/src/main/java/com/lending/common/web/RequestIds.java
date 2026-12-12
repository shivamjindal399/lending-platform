package com.lending.common.web;

import org.slf4j.MDC;

/** Access to the current request's correlation id, stored in the logging MDC. */
public final class RequestIds {

    public static final String MDC_KEY = "requestId";

    private RequestIds() {
    }

    public static String current() {
        return MDC.get(MDC_KEY);
    }
}
