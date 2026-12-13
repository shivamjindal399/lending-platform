package com.lending.auth.method;

import java.util.Map;

/**
 * Method-specific input stays a simple map (mobile + otp, email + otp, userId + mpin, ...),
 * so the API contract does not change when a method is added.
 */
public record AuthRequest(Map<String, String> params, ClientInfo client) {

    public String param(String name) {
        String value = params == null ? null : params.get(name);
        return value == null ? null : value.trim();
    }
}
